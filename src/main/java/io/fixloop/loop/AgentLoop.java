package io.fixloop.loop;

import io.fixloop.feedback.*;
import io.fixloop.guard.Decision;
import io.fixloop.guard.Guardrail;
import io.fixloop.guard.HitlStateMachine;
import io.fixloop.llm.LlmClient;
import io.fixloop.llm.Message;
import io.fixloop.memory.MemoryStore;
import io.fixloop.model.*;
import io.fixloop.tools.ToolDispatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Agent 主循环（§A.4-A 必须自实现）。
 *
 * <p>每轮：组织上下文 → 调 LLM → 解析 JSON 动作 → 护栏 → 分发执行 → 回灌反馈 → 停机判断。
 * 非法 JSON 回灌重试，超过 {@code maxRetries} 停机。
 */
public class AgentLoop {

    private final LlmClient llm;
    private final ActionParser parser;
    private final Guardrail guardrail;
    private final ToolDispatcher dispatcher;
    private final FailureClassifier classifier;
    private final FeedbackInjector injector;
    private final TerminationDecider decider;
    private final MemoryStore memory;
    private final HitlStateMachine hitl;
    private final HitlResolver resolver;
    private final int maxRounds;
    private final int maxRetries;

    public AgentLoop(LlmClient llm, ActionParser parser, Guardrail guardrail, ToolDispatcher dispatcher,
                     FailureClassifier classifier, FeedbackInjector injector, TerminationDecider decider,
                     MemoryStore memory, HitlStateMachine hitl, HitlResolver resolver,
                     int maxRounds, int maxRetries) {
        this.llm = llm;
        this.parser = parser;
        this.guardrail = guardrail;
        this.dispatcher = dispatcher;
        this.classifier = classifier;
        this.injector = injector;
        this.decider = decider;
        this.memory = memory;
        this.hitl = hitl;
        this.resolver = resolver;
        this.maxRounds = maxRounds;
        this.maxRetries = maxRetries;
    }

    public RunResult run() {
        int round = 0;
        int malformedCount = 0;
        String feedback = "请运行测试，分析失败并修复。";
        TestResult lastTestResult = null;
        List<FixAttempt> attempts = new ArrayList<>();

        while (true) {
            round++;
            if (round > maxRounds) {
                return new RunResult(RunState.TERMINATED, round - 1, attempts, lastTestResult, "max rounds");
            }
            List<Message> context = List.of(
                    new Message("system", "你是修复 agent。每步只输出一个 JSON 动作：{\"tool\":..,\"args\":{..}}。"),
                    new Message("user", feedback)
            );
            String raw = llm.complete(context);

            Action action;
            try {
                action = parser.parse(raw);
            } catch (MalformedActionException e) {
                malformedCount++;
                feedback = "你的上一次输出不是合法 JSON 动作：" + e.getMessage() + "。请只输出 {\"tool\":..,\"args\":{..}}。";
                if (malformedCount > maxRetries) {
                    return new RunResult(RunState.TERMINATED, round, attempts, lastTestResult, "malformed");
                }
                continue;
            }

            if (guardrail.check(action) == Decision.INTERCEPT) {
                hitl.pause(action);
                if (resolver.approve(action)) {
                    hitl.approve();
                } else {
                    feedback = hitl.deny();
                    continue;
                }
            }

            ActionResult result = dispatcher.dispatch(action);

            if (result.structuredResult() != null) {
                TestResult tr = result.structuredResult();
                List<Classification> cls = tr.failures().stream().map(classifier::classify).toList();
                FixAttempt attempt = lastTestResult == null
                        ? null
                        : new FixAttempt(round, action, lastTestResult, tr, tr.failureCount() - lastTestResult.failureCount());
                if (attempt != null) {
                    attempts.add(attempt);
                }
                feedback = injector.inject(tr, cls, attempt, round, maxRounds);
                Set<String> sig = signature(tr, cls);
                if (decider.record(round, tr, sig)) {
                    String reason = tr.passed() ? "passed" : (round >= maxRounds ? "max rounds" : "no progress");
                    return new RunResult(RunState.TERMINATED, round, attempts, tr, reason);
                }
                for (Classification c : cls) {
                    memory.append(EntryType.FIX_HISTORY, c.type() + "|" + tr.failures().get(cls.indexOf(c)).className()
                            + "#" + tr.failures().get(cls.indexOf(c)).testName(), action.toolName());
                }
                lastTestResult = tr;
            } else {
                feedback = result.success() ? result.output() : "工具失败：" + result.output();
            }
        }
    }

    private static Set<String> signature(TestResult tr, List<Classification> cls) {
        List<Failure> fs = tr.failures();
        java.util.HashSet<String> sig = new java.util.HashSet<>();
        for (int i = 0; i < fs.size(); i++) {
            Failure f = fs.get(i);
            FailureType t = i < cls.size() ? cls.get(i).type() : FailureType.EXCEPTION;
            sig.add(f.className() + "#" + f.testName() + "|" + t);
        }
        return sig;
    }
}

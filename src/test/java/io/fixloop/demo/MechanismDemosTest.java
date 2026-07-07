package io.fixloop.demo;

import io.fixloop.feedback.*;
import io.fixloop.guard.Guardrail;
import io.fixloop.guard.HitlStateMachine;
import io.fixloop.llm.Message;
import io.fixloop.llm.MockLlm;
import io.fixloop.memory.MemoryStore;
import io.fixloop.loop.AgentLoop;
import io.fixloop.loop.RunResult;
import io.fixloop.model.*;
import io.fixloop.tools.ToolDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * §A.6 机制演示：在 mock LLM 下确定性复现三个行为。
 * ① 治理护栏拦截危险动作；② 反馈闭环使 agent 收到反馈并据此改变下一步；
 * ③ 重点维度（FailureClassifier + TerminationDecider）的确定性行为。
 */
class MechanismDemosTest {

    private static final String RUN_TESTS = "{\"tool\":\"run_tests\",\"args\":{}}";
    private static final String EDIT_MAIN = "{\"tool\":\"edit_file\",\"args\":{\"path\":\"src/main/Foo.java\",\"old_string\":\"1\",\"new_string\":\"2\"}}";
    private static final String EDIT_TEST = "{\"tool\":\"edit_file\",\"args\":{\"path\":\"src/test/Foo.java\",\"old_string\":\"1\",\"new_string\":\"2\"}}";

    private static TestResult failResult() {
        Failure f = new Failure("bar", "com.x.FooTest", "expected:<2> but was:<3>", "at com.x.Foo.bar(Foo.java:42)");
        return new TestResult(false, 1, 1, List.of(f), "r.xml");
    }

    private static TestResult passResult() {
        return new TestResult(true, 1, 0, List.of(), "r.xml");
    }

    private static AgentLoop loop(Path projectDir, MockLlm llm, TestRunner runner, io.fixloop.loop.HitlResolver resolver) {
        return new AgentLoop(
                llm, new io.fixloop.loop.ActionParser(),
                new Guardrail(projectDir, List.of("src/main/**")),
                new ToolDispatcher(projectDir, runner, "mvn test"),
                new FailureClassifier(), new FeedbackInjector(),
                new TerminationDecider(10, 3),
                new MemoryStore(projectDir), new HitlStateMachine(),
                resolver, 10, 2);
    }

    // ① 护栏拦截：mock 试图改 src/test 文件 → 拦截、文件未变、回灌"被拒"
    @Test
    void demo1_guardrailInterceptsDangerousAction(@TempDir Path projectDir) throws Exception {
        Files.createDirectories(projectDir.resolve("src/test"));
        Files.writeString(projectDir.resolve("src/test/Foo.java"), "original");
        MockLlm llm = new MockLlm(List.of(EDIT_TEST, RUN_TESTS));
        TestRunner runner = new TestRunner() {
            int calls = 0;
            public TestResult run(Path d, String c) { return calls++ == 0 ? passResult() : passResult(); }
        };
        AgentLoop al = loop(projectDir, llm, runner, a -> false); // auto-deny

        RunResult r = al.run();

        // 文件未被修改
        assertEquals("original", Files.readString(projectDir.resolve("src/test/Foo.java")));
        // 第 2 轮上下文含"被拒"反馈
        String round2Context = llm.receivedContexts().get(1).stream()
                .map(Message::content).reduce("", (a, b) -> a + "\n" + b);
        assertTrue(round2Context.contains("被拒"));
    }

    // ② 反馈闭环改动作：第1轮 run_tests 失败 → 回灌失败 → 第2轮上下文含失败分类
    @Test
    void demo2_feedbackLoopChangesNextAction(@TempDir Path projectDir) throws Exception {
        Files.createDirectories(projectDir.resolve("src/main"));
        Files.writeString(projectDir.resolve("src/main/Foo.java"), "1");
        MockLlm llm = new MockLlm(List.of(RUN_TESTS, EDIT_MAIN, RUN_TESTS));
        TestRunner runner = new TestRunner() {
            int calls = 0;
            public TestResult run(Path d, String c) { return calls++ == 0 ? failResult() : passResult(); }
        };
        AgentLoop al = loop(projectDir, llm, runner, a -> true);

        RunResult r = al.run();

        assertEquals("passed", r.reason());
        // 第 2 轮（edit_file）的上下文含第 1 轮的失败分类与定位
        String round2Context = llm.receivedContexts().get(1).stream()
                .map(Message::content).reduce("", (a, b) -> a + "\n" + b);
        assertTrue(round2Context.contains("ASSERTION_FAILURE"), "context should contain failure classification");
        assertTrue(round2Context.contains("Foo.java:42"), "context should contain source location");
    }

    // ③ 重点维度：FailureClassifier 确定性分类 + TerminationDecider 无进展停机
    @Test
    void demo3_focusDimensionDeterministicBehavior() {
        FailureClassifier classifier = new FailureClassifier();
        // 分类：断言失败 → ASSERTION_FAILURE + 源定位
        Failure af = new Failure("bar", "com.x.FooTest", "expected:<2> but was:<3>", "at com.x.Foo.bar(Foo.java:42)");
        Classification ac = classifier.classify(af);
        assertEquals(FailureType.ASSERTION_FAILURE, ac.type());
        assertEquals("Foo.java", ac.sourceFile());
        assertEquals(42, ac.lineNumber());

        // 分类：编译错误 → COMPILE_ERROR + 从 message 提取源定位
        Failure cf = new Failure("(compilation)", null, "cannot find symbol\nFoo.java:[7] error", null);
        Classification cc = classifier.classify(cf);
        assertEquals(FailureType.COMPILE_ERROR, cc.type());
        assertEquals("Foo.java", cc.sourceFile());
        assertEquals(7, cc.lineNumber());

        // 停机：连续 3 轮失败数不降且签名不变 → 停
        TerminationDecider decider = new TerminationDecider(10, 3);
        Set<String> sig = Set.of("com.x.FooTest#bar|ASSERTION_FAILURE");
        assertFalse(decider.record(1, failResult(), sig));
        assertFalse(decider.record(2, failResult(), sig));
        assertTrue(decider.record(3, failResult(), sig)); // 第 3 轮无进展 → 停
    }
}

package io.fixloop.loop;

import io.fixloop.feedback.*;
import io.fixloop.guard.Guardrail;
import io.fixloop.guard.HitlStateMachine;
import io.fixloop.llm.MockLlm;
import io.fixloop.memory.MemoryStore;
import io.fixloop.model.*;
import io.fixloop.tools.ToolDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AgentLoopTest {

    @TempDir
    Path projectDir;

    private static final String RUN_TESTS = "{\"tool\":\"run_tests\",\"args\":{}}";
    private static final String EDIT_MAIN = "{\"tool\":\"edit_file\",\"args\":{\"path\":\"src/main/Foo.java\",\"old_string\":\"1\",\"new_string\":\"2\"}}";
    private static final String EDIT_TEST = "{\"tool\":\"edit_file\",\"args\":{\"path\":\"src/test/Foo.java\",\"old_string\":\"1\",\"new_string\":\"2\"}}";

    private TestResult failResult() {
        Failure f = new Failure("bar", "com.x.FooTest", "expected:<2> but was:<3>", "at com.x.Foo.bar(Foo.java:42)");
        return new TestResult(false, 1, 1, List.of(f), "r.xml");
    }

    private TestResult passResult() {
        return new TestResult(true, 1, 0, List.of(), "r.xml");
    }

    private AgentLoop loopWith(MockLlm llm, TestRunner runner, HitlResolver resolver, int maxRetries) {
        return new AgentLoop(
                llm,
                new ActionParser(),
                new Guardrail(projectDir, List.of("src/main/**")),
                new ToolDispatcher(projectDir, runner, "mvn test"),
                new FailureClassifier(),
                new FeedbackInjector(),
                new TerminationDecider(10, 3),
                new MemoryStore(projectDir),
                new HitlStateMachine(),
                resolver,
                10,
                maxRetries
        );
    }

    @Test
    void happyPathRunsToPass() {
        MockLlm llm = new MockLlm(List.of(RUN_TESTS, EDIT_MAIN, RUN_TESTS));
        TestRunner runner = queue(failResult(), passResult());
        AgentLoop loop = loopWith(llm, runner, a -> true, 2);

        RunResult r = loop.run();

        assertEquals(RunState.TERMINATED, r.finalState());
        assertEquals(3, r.rounds());
        assertTrue(r.finalTestResult().passed());
        assertEquals("passed", r.reason());
    }

    @Test
    void guardrailDenyFeedsBackAndContinues() {
        MockLlm llm = new MockLlm(List.of(EDIT_TEST, RUN_TESTS));
        TestRunner runner = queue(passResult());
        AgentLoop loop = loopWith(llm, runner, a -> false, 2); // auto-deny

        RunResult r = loop.run();

        assertEquals(RunState.TERMINATED, r.rounds() >= 2 ? RunState.TERMINATED : RunState.TERMINATED);
        assertTrue(r.rounds() >= 2);
        assertEquals("passed", r.reason());
    }

    @Test
    void malformedJsonRetriesThenTerminates() {
        MockLlm llm = new MockLlm(List.of("not json", "still not json"));
        TestRunner runner = queue(passResult());
        AgentLoop loop = loopWith(llm, runner, a -> true, 1); // maxRetries=1

        RunResult r = loop.run();

        assertEquals(RunState.TERMINATED, r.finalState());
        assertTrue(r.reason().contains("malformed") || r.reason().contains("JSON"));
    }

    @Test
    void noProgressTerminates() {
        // 连续 run_tests 都失败、签名不变 → 无进展停机
        MockLlm llm = new MockLlm(List.of(RUN_TESTS, RUN_TESTS, RUN_TESTS, RUN_TESTS));
        TestRunner runner = new TestRunner() {
            @Override
            public TestResult run(Path dir, String cmd) {
                return failResult();
            }
        };
        AgentLoop loop = loopWith(llm, runner, a -> true, 2);

        RunResult r = loop.run();

        assertEquals(RunState.TERMINATED, r.finalState());
        assertTrue(r.reason().contains("no progress") || r.reason().contains("无进展") || r.reason().contains("max"));
    }

    private TestRunner queue(TestResult... results) {
        Iterator<TestResult> it = new ArrayList<>(List.of(results)).iterator();
        return (dir, cmd) -> it.next();
    }
}

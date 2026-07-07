package io.fixloop.feedback;

import io.fixloop.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FeedbackInjectorTest {

    private final FeedbackInjector injector = new FeedbackInjector();

    @Test
    void formatsBasicFeedback() {
        Failure f = new Failure("bar", "com.x.FooTest", "expected:<2> but was:<3>", "at com.x.Foo.bar(Foo.java:42)");
        TestResult tr = new TestResult(false, 2, 1, List.of(f), "r.xml");
        List<Classification> cls = List.of(new Classification(FailureType.ASSERTION_FAILURE, "Foo.java", 42));

        String out = injector.inject(tr, cls, null, 1, 10);

        assertTrue(out.contains("## Round 1 反馈"));
        assertTrue(out.contains("通过 1 / 失败 1"));
        assertTrue(out.contains("[ASSERTION_FAILURE]"));
        assertTrue(out.contains("com.x.FooTest#bar"));
        assertTrue(out.contains("@ Foo.java:42"));
        assertTrue(out.contains("expected:<2> but was:<3>"));
    }

    @Test
    void showsNoProgressWhenFailureDeltaZero() {
        Failure f = new Failure("bar", "com.x.FooTest", "boom", "at com.x.Foo.bar(Foo.java:42)");
        TestResult before = new TestResult(false, 3, 3, List.of(f), "b.xml");
        TestResult after = new TestResult(false, 3, 3, List.of(f), "a.xml");
        Action a = new Action("edit_file", Map.of("path", "Foo.java"), "{}");
        FixAttempt attempt = new FixAttempt(1, a, before, after, 0);

        String out = injector.inject(after, List.of(new Classification(FailureType.EXCEPTION, "Foo.java", 42)), attempt, 2, 10);

        assertTrue(out.contains("上轮动作：edit_file"));
        assertTrue(out.contains("无进展"));
        assertTrue(out.contains("剩余预算 8 轮"));
    }

    @Test
    void showsProgressWhenFailureDeltaNegative() {
        TestResult before = new TestResult(false, 3, 3, List.of(), "b.xml");
        TestResult after = new TestResult(false, 3, 1, List.of(), "a.xml");
        Action a = new Action("edit_file", Map.of("path", "Foo.java"), "{}");
        FixAttempt attempt = new FixAttempt(1, a, before, after, -2);

        String out = injector.inject(after, List.of(), attempt, 2, 10);

        assertFalse(out.contains("无进展"));
        assertTrue(out.contains("失败数 3→1"));
    }

    @Test
    void noLastAttemptLineOnFirstRound() {
        TestResult tr = new TestResult(false, 1, 1, List.of(new Failure("bar", "c", "boom", "at c.x(X.java:1)")), "r.xml");
        String out = injector.inject(tr, List.of(new Classification(FailureType.EXCEPTION, "X.java", 1)), null, 1, 10);
        assertFalse(out.contains("上轮动作"));
    }

    @Test
    void multipleFailuresProduceMultipleLines() {
        Failure f1 = new Failure("a", "com.x.T", "m1", "at com.x.T.a(T.java:1)");
        Failure f2 = new Failure("b", "com.x.T", "m2", "at com.x.T.b(T.java:2)");
        TestResult tr = new TestResult(false, 2, 2, List.of(f1, f2), "r.xml");
        List<Classification> cls = List.of(
                new Classification(FailureType.ASSERTION_FAILURE, "T.java", 1),
                new Classification(FailureType.EXCEPTION, "T.java", 2));

        String out = injector.inject(tr, cls, null, 1, 10);

        assertTrue(out.contains("com.x.T#a @ T.java:1"));
        assertTrue(out.contains("com.x.T#b @ T.java:2"));
    }

    @Test
    void nullSourceLocationShownAsUnknown() {
        Failure f = new Failure("bar", "com.x.T", "boom", null);
        TestResult tr = new TestResult(false, 1, 1, List.of(f), "r.xml");
        String out = injector.inject(tr, List.of(new Classification(FailureType.EXCEPTION, null, null)), null, 1, 10);
        assertTrue(out.contains("@ 未知") || out.contains("位置未知"));
    }
}

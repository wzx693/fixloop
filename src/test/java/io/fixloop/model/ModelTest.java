package io.fixloop.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModelTest {

    @Test
    void failureTypeHasExactlyFiveValues() {
        FailureType[] values = FailureType.values();
        assertEquals(5, values.length);
        assertTrue(java.util.EnumSet.of(
                FailureType.COMPILE_ERROR,
                FailureType.ASSERTION_FAILURE,
                FailureType.EXCEPTION,
                FailureType.TIMEOUT,
                FailureType.MISSING_DEPENDENCY
        ).containsAll(java.util.Arrays.asList(values)));
    }

    @Test
    void failureHoldsRawParsedFieldsWithoutTypeOrSourceLocation() {
        Failure f = new Failure("bar", "com.x.FooTest", "expected:<2> but was:<3>", "at com.x.Foo.bar(Foo.java:42)");
        assertEquals("bar", f.testName());
        assertEquals("com.x.FooTest", f.className());
        assertEquals("expected:<2> but was:<3>", f.message());
        assertEquals("at com.x.Foo.bar(Foo.java:42)", f.stackTrace());
        // 冷启动修订：Failure 不再持有 type/sourceFile/lineNumber——由编译器保证组件数
    }

    @Test
    void classificationCarriesTypeAndSourceLocation() {
        Classification c = new Classification(FailureType.ASSERTION_FAILURE, "Foo.java", 42);
        assertEquals(FailureType.ASSERTION_FAILURE, c.type());
        assertEquals("Foo.java", c.sourceFile());
        assertEquals(42, c.lineNumber());
    }

    @Test
    void classificationAllowsNullSourceLocation() {
        Classification c = new Classification(FailureType.EXCEPTION, null, null);
        assertNull(c.sourceFile());
        assertNull(c.lineNumber());
    }

    @Test
    void testResultAggregatesFailures() {
        Failure f = new Failure("bar", "com.x.FooTest", "boom", "at x");
        TestResult tr = new TestResult(false, 3, 1, List.of(f), "target/surefire-reports/x.xml");
        assertFalse(tr.passed());
        assertEquals(3, tr.runCount());
        assertEquals(1, tr.failureCount());
        assertEquals(1, tr.failures().size());
        assertEquals("target/surefire-reports/x.xml", tr.reportXmlPath());
    }

    @Test
    void actionHoldsToolNameArgsAndRawJson() {
        Action a = new Action("edit_file", Map.of("path", "Foo.java"), "{\"tool\":\"edit_file\"}");
        assertEquals("edit_file", a.toolName());
        assertEquals("Foo.java", a.args().get("path"));
        assertEquals("{\"tool\":\"edit_file\"}", a.rawJson());
    }

    @Test
    void actionResultCarriesStructuredTestResult() {
        TestResult tr = new TestResult(true, 2, 0, List.of(), "r.xml");
        ActionResult ar = new ActionResult(true, "Tests run: 2, Failures: 0", tr);
        assertTrue(ar.success());
        assertEquals("Tests run: 2, Failures: 0", ar.output());
        assertEquals(tr, ar.structuredResult());
    }

    @Test
    void runStateHasThreeStates() {
        assertEquals(3, RunState.values().length);
        assertSame(RunState.RUNNING, RunState.valueOf("RUNNING"));
        assertSame(RunState.PAUSED_PENDING_APPROVAL, RunState.valueOf("PAUSED_PENDING_APPROVAL"));
        assertSame(RunState.TERMINATED, RunState.valueOf("TERMINATED"));
    }

    @Test
    void entryTypeHasTwoValues() {
        assertEquals(2, EntryType.values().length);
        assertSame(EntryType.TEST_COMMAND, EntryType.valueOf("TEST_COMMAND"));
        assertSame(EntryType.FIX_HISTORY, EntryType.valueOf("FIX_HISTORY"));
    }

    @Test
    void memoryEntryHoldsTypeKeyValueTimestamp() {
        MemoryEntry e = new MemoryEntry(EntryType.FIX_HISTORY, "com.x.FooTest#bar|ASSERTION_FAILURE", "edit_file Foo.java", 1700000000L);
        assertEquals(EntryType.FIX_HISTORY, e.type());
        assertEquals("com.x.FooTest#bar|ASSERTION_FAILURE", e.key());
        assertEquals("edit_file Foo.java", e.value());
        assertEquals(1700000000L, e.timestamp());
    }

    @Test
    void fixAttemptCapturesBeforeAfterAndDelta() {
        Action a = new Action("edit_file", Map.of(), "{}");
        TestResult before = new TestResult(false, 3, 3, List.of(), "b.xml");
        TestResult after = new TestResult(false, 3, 1, List.of(), "a.xml");
        FixAttempt fa = new FixAttempt(1, a, before, after, -2);
        assertEquals(1, fa.round());
        assertEquals(-2, fa.failureDelta());
    }
}

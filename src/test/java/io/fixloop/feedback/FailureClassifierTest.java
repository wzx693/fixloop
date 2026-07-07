package io.fixloop.feedback;

import io.fixloop.model.Classification;
import io.fixloop.model.Failure;
import io.fixloop.model.FailureType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FailureClassifierTest {

    private final FailureClassifier classifier = new FailureClassifier();

    // --- 五类各至少 2 例 ---

    @Test
    void compileErrorFromMessageWithSourceLocation() {
        Failure f = new Failure("(compilation)", null,
                "[ERROR] src/main/java/com/x/Foo.java:[42,5] cannot find symbol", null);
        Classification c = classifier.classify(f);
        assertEquals(FailureType.COMPILE_ERROR, c.type());
        assertEquals("Foo.java", c.sourceFile());
        assertEquals(42, c.lineNumber());
    }

    @Test
    void compileErrorWithoutFileLineYieldsNullLocation() {
        Failure f = new Failure("(compilation)", null, "BUILD FAILURE\nCOMPILATION ERROR\nno file info", null);
        Classification c = classifier.classify(f);
        assertEquals(FailureType.COMPILE_ERROR, c.type());
        assertNull(c.sourceFile());
        assertNull(c.lineNumber());
    }

    @Test
    void missingDependencyViaNoClassDefFoundError() {
        Failure f = new Failure("bar", "com.x.FooTest",
                "java.lang.NoClassDefFoundError: com/x/Missing",
                "at com.x.Foo.bar(Foo.java:10)\nat java.base/java.lang.Thread.run(Thread.java:834)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.MISSING_DEPENDENCY, c.type());
        assertEquals("Foo.java", c.sourceFile());
        assertEquals(10, c.lineNumber());
    }

    @Test
    void missingDependencyViaClassNotFoundException() {
        Failure f = new Failure("bar", "com.x.FooTest",
                "java.lang.ClassNotFoundException: com.x.Missing",
                "at com.x.Foo.bar(Foo.java:7)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.MISSING_DEPENDENCY, c.type());
    }

    @Test
    void timeout() {
        Failure f = new Failure("slow", "com.x.SlowTest",
                "test timed out after 1000 milliseconds",
                "at com.x.Slow.slow(Slow.java:5)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.TIMEOUT, c.type());
        assertEquals("Slow.java", c.sourceFile());
        assertEquals(5, c.lineNumber());
    }

    @Test
    void assertionFailureViaExpectedActual() {
        Failure f = new Failure("baz", "com.x.FooTest",
                "expected:<2> but was:<3>",
                "at com.x.Foo.baz(Foo.java:42)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.ASSERTION_FAILURE, c.type());
        assertEquals("Foo.java", c.sourceFile());
        assertEquals(42, c.lineNumber());
    }

    @Test
    void assertionFailureViaAssertionFailedError() {
        Failure f = new Failure("baz", "com.x.FooTest",
                "org.opentest4j.AssertionFailedError: boom",
                "at com.x.Foo.baz(Foo.java:42)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.ASSERTION_FAILURE, c.type());
    }

    @Test
    void exceptionAsFallback() {
        Failure f = new Failure("bar", "com.x.FooTest",
                "java.lang.NullPointerException: boom",
                "at com.x.Foo.bar(Foo.java:10)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.EXCEPTION, c.type());
        assertEquals("Foo.java", c.sourceFile());
        assertEquals(10, c.lineNumber());
    }

    // --- 优先级：首匹配胜出 ---

    @Test
    void priorityMissingDependencyBeatsAssertionFailure() {
        Failure f = new Failure("x", "c",
                "org.opentest4j.AssertionFailedError: ... java.lang.NoClassDefFoundError: z",
                "at c.X.x(X.java:1)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.MISSING_DEPENDENCY, c.type());
    }

    @Test
    void priorityCompileErrorBeatsAll() {
        Failure f = new Failure("(compilation)", null,
                "cannot find symbol ... NoClassDefFoundError ... test timed out",
                "at c.X.x(X.java:1)");
        Classification c = classifier.classify(f);
        assertEquals(FailureType.COMPILE_ERROR, c.type());
    }

    // --- 栈帧选取 ---

    @Test
    void stackFrameSkipsJavaAndJunitFrames() {
        Failure f = new Failure("bar", "com.x.FooTest",
                "java.lang.NullPointerException: boom",
                "at java.base/java.lang.reflect.Method.invoke(Method.java:568)\n"
                        + "at com.x.Foo.bar(Foo.java:42)\n"
                        + "at org.junit.platform.engine.support.hierarchical.JupiterTestEngine.execute(Jupiter.java:1)");
        Classification c = classifier.classify(f);
        assertEquals("Foo.java", c.sourceFile());
        assertEquals(42, c.lineNumber());
    }

    @Test
    void noUserFrameYieldsNullLocation() {
        Failure f = new Failure("bar", "com.x.FooTest",
                "java.lang.NullPointerException: boom",
                "at java.base/java.lang.Thread.run(Thread.java:834)");
        Classification c = classifier.classify(f);
        assertNull(c.sourceFile());
        assertNull(c.lineNumber());
    }

    @Test
    void emptyStackTraceYieldsNullLocation() {
        Failure f = new Failure("bar", "com.x.FooTest", "java.lang.NullPointerException", null);
        Classification c = classifier.classify(f);
        assertEquals(FailureType.EXCEPTION, c.type());
        assertNull(c.sourceFile());
        assertNull(c.lineNumber());
    }
}

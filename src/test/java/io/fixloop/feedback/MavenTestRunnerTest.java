package io.fixloop.feedback;

import io.fixloop.model.Failure;
import io.fixloop.model.TestResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MavenTestRunnerTest {

    private static final String SUITE_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <testsuite name="com.x.FooTest" tests="2" skipped="0" failures="1" errors="0" time="0.1">
              <testcase name="bar" classname="com.x.FooTest" time="0.05"/>
              <testcase name="baz" classname="com.x.FooTest" time="0.05">
                <failure message="expected:&lt;2&gt; but was:&lt;3&gt;">expected:&lt;2&gt; but was:&lt;3&gt;
            at com.x.Foo.baz(Foo.java:42)</failure>
              </testcase>
            </testsuite>
            """;

    private static final String PASSING_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <testsuite name="com.x.OkTest" tests="2" skipped="0" failures="0" errors="0" time="0.1">
              <testcase name="a" classname="com.x.OkTest" time="0.05"/>
              <testcase name="b" classname="com.x.OkTest" time="0.05"/>
            </testsuite>
            """;

    @TempDir
    Path projectDir;

    private void writeSurefire(String xml) throws Exception {
        Path reports = Files.createDirectories(projectDir.resolve("target/surefire-reports"));
        Files.writeString(reports.resolve("TEST-com.x.FooTest.xml"), xml);
    }

    @Test
    void successfulRunProducesPassedResult() throws Exception {
        writeSurefire(PASSING_XML);
        ProcessExecutor executor = (cmd, dir) -> new ProcessResult(0, "BUILD SUCCESS", "");
        MavenTestRunner runner = new MavenTestRunner(executor, new FailureParser());

        TestResult tr = runner.run(projectDir, "mvn test");

        assertTrue(tr.passed());
        assertEquals(2, tr.runCount());
        assertEquals(0, tr.failureCount());
    }

    @Test
    void failingRunProducesFailures() throws Exception {
        writeSurefire(SUITE_XML);
        ProcessExecutor executor = (cmd, dir) -> new ProcessResult(1, "BUILD FAILURE", "");
        MavenTestRunner runner = new MavenTestRunner(executor, new FailureParser());

        TestResult tr = runner.run(projectDir, "mvn test");

        assertFalse(tr.passed());
        assertEquals(2, tr.runCount());
        assertEquals(1, tr.failureCount());
        Failure f = tr.failures().get(0);
        assertEquals("baz", f.testName());
        assertTrue(f.stackTrace().contains("at com.x.Foo.baz(Foo.java:42)"));
    }

    @Test
    void compileFailureProducesSyntheticFailure() {
        ProcessExecutor executor = (cmd, dir) -> new ProcessResult(1,
                "[ERROR] COMPILATION ERROR\n[ERROR] Foo.java:[42,5] cannot find symbol", "");
        MavenTestRunner runner = new MavenTestRunner(executor, new FailureParser());

        TestResult tr = runner.run(projectDir, "mvn test");

        assertFalse(tr.passed());
        assertEquals(1, tr.failures().size());
        Failure f = tr.failures().get(0);
        assertEquals("(compilation)", f.testName());
        assertNull(f.className());
        assertNull(f.stackTrace());
        assertTrue(f.message().contains("COMPILATION ERROR"));
    }

    @Test
    void preservesReportXmlPath() throws Exception {
        writeSurefire(SUITE_XML);
        ProcessExecutor executor = (cmd, dir) -> new ProcessResult(1, "BUILD FAILURE", "");
        MavenTestRunner runner = new MavenTestRunner(executor, new FailureParser());

        TestResult tr = runner.run(projectDir, "mvn test");

        assertNotNull(tr.reportXmlPath());
        assertTrue(tr.reportXmlPath().contains("surefire-reports"));
    }
}

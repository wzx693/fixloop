package io.fixloop.feedback;

import io.fixloop.model.Failure;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FailureParserTest {

    private final FailureParser parser = new FailureParser();

    @Test
    void parsesAssertionFailure() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <testsuite name="com.x.FooTest" tests="2" skipped="0" failures="1" errors="0" time="0.1">
                  <testcase name="bar" classname="com.x.FooTest" time="0.05"/>
                  <testcase name="baz" classname="com.x.FooTest" time="0.05">
                    <failure type="org.opentest4j.AssertionFailedError" message="expected:&lt;2&gt; but was:&lt;3&gt;">expected:&lt;2&gt; but was:&lt;3&gt;
                at com.x.Foo.baz(Foo.java:42)</failure>
                  </testcase>
                </testsuite>
                """;
        ParsedReport report = parser.parse(xml);
        assertEquals(2, report.runCount());
        assertEquals(1, report.failureCount());
        List<Failure> failures = report.failures();
        assertEquals(1, failures.size());
        Failure f = failures.get(0);
        assertEquals("baz", f.testName());
        assertEquals("com.x.FooTest", f.className());
        assertTrue(f.message().contains("expected"));
        assertTrue(f.stackTrace().contains("at com.x.Foo.baz(Foo.java:42)"));
    }

    @Test
    void parsesErrorException() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <testsuite name="com.x.BarTest" tests="1" skipped="0" failures="0" errors="1" time="0.1">
                  <testcase name="qux" classname="com.x.BarTest" time="0.05">
                    <error type="java.lang.NullPointerException" message="something null">something null
                at com.x.Bar.qux(Bar.java:10)</error>
                  </testcase>
                </testsuite>
                """;
        ParsedReport report = parser.parse(xml);
        assertEquals(1, report.runCount());
        assertEquals(1, report.failureCount());
        Failure f = report.failures().get(0);
        assertEquals("qux", f.testName());
        assertEquals("com.x.BarTest", f.className());
        assertTrue(f.stackTrace().contains("at com.x.Bar.qux(Bar.java:10)"));
    }

    @Test
    void parsesAllPassing() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <testsuite name="com.x.OkTest" tests="2" skipped="0" failures="0" errors="0" time="0.1">
                  <testcase name="a" classname="com.x.OkTest" time="0.05"/>
                  <testcase name="b" classname="com.x.OkTest" time="0.05"/>
                </testsuite>
                """;
        ParsedReport report = parser.parse(xml);
        assertEquals(2, report.runCount());
        assertEquals(0, report.failureCount());
        assertTrue(report.failures().isEmpty());
    }

    @Test
    void multipleFailuresInOneSuite() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <testsuite name="com.x.MultiTest" tests="3" skipped="0" failures="2" errors="0" time="0.1">
                  <testcase name="ok" classname="com.x.MultiTest" time="0.01"/>
                  <testcase name="f1" classname="com.x.MultiTest" time="0.01">
                    <failure message="boom1">boom1</failure>
                  </testcase>
                  <testcase name="f2" classname="com.x.MultiTest" time="0.01">
                    <failure message="boom2">boom2</failure>
                  </testcase>
                </testsuite>
                """;
        ParsedReport report = parser.parse(xml);
        assertEquals(3, report.runCount());
        assertEquals(2, report.failureCount());
        assertEquals(2, report.failures().size());
        assertEquals("f1", report.failures().get(0).testName());
        assertEquals("f2", report.failures().get(1).testName());
    }

    @Test
    void emptyXmlReturnsEmptyReport() {
        ParsedReport report = parser.parse("");
        assertEquals(0, report.runCount());
        assertEquals(0, report.failureCount());
        assertTrue(report.failures().isEmpty());
    }
}

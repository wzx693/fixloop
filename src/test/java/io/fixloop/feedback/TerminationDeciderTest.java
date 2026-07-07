package io.fixloop.feedback;

import io.fixloop.model.Failure;
import io.fixloop.model.TestResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TerminationDeciderTest {

    private static TestResult result(int run, int fail) {
        Failure[] fs = new Failure[fail];
        for (int i = 0; i < fail; i++) {
            fs[i] = new Failure("t" + i, "c", "m", "at c.x(X.java:1)");
        }
        return new TestResult(fail == 0, run, fail, List.of(fs), "r.xml");
    }

    private static Set<String> sig(String... entries) {
        return Set.of(entries);
    }

    @Test
    void terminatesWhenAllPassed() {
        TerminationDecider d = new TerminationDecider(10, 3);
        assertTrue(d.record(1, result(2, 0), sig()));
    }

    @Test
    void terminatesAtMaxRounds() {
        TerminationDecider d = new TerminationDecider(5, 99);
        assertFalse(d.record(1, result(2, 1), sig("c#t0|EXCEPTION")));
        assertFalse(d.record(2, result(2, 1), sig("c#t0|EXCEPTION")));
        assertFalse(d.record(3, result(2, 1), sig("c#t0|EXCEPTION")));
        assertFalse(d.record(4, result(2, 1), sig("c#t0|EXCEPTION")));
        assertTrue(d.record(5, result(2, 1), sig("c#t0|EXCEPTION")));
    }

    @Test
    void doesNotTerminateEarlyWithFailures() {
        TerminationDecider d = new TerminationDecider(10, 3);
        assertFalse(d.record(1, result(2, 1), sig("c#t0|EXCEPTION")));
        assertFalse(d.record(2, result(2, 1), sig("c#t0|EXCEPTION")));
    }

    @Test
    void doesNotTerminateWhenFailureCountDecreasing() {
        TerminationDecider d = new TerminationDecider(10, 3);
        assertFalse(d.record(1, result(3, 3), sig("c#t0|EXCEPTION", "c#t1|EXCEPTION", "c#t2|EXCEPTION")));
        assertFalse(d.record(2, result(3, 2), sig("c#t0|EXCEPTION", "c#t1|EXCEPTION")));
        // 失败数下降 → 即使签名子集相同也不停
        assertFalse(d.record(3, result(3, 1), sig("c#t0|EXCEPTION")));
    }

    @Test
    void doesNotTerminateWhenSignatureChangesButCountSame() {
        TerminationDecider d = new TerminationDecider(10, 3);
        assertFalse(d.record(1, result(2, 1), sig("c#t0|EXCEPTION")));
        assertFalse(d.record(2, result(2, 1), sig("c#t1|EXCEPTION"))); // 签名变了
        assertFalse(d.record(3, result(2, 1), sig("c#t2|EXCEPTION"))); // 签名又变了
    }

    @Test
    void terminatesWhenCountSameAndSignatureSameForNConsecutiveRounds() {
        TerminationDecider d = new TerminationDecider(10, 3);
        Set<String> s = sig("c#t0|EXCEPTION");
        assertFalse(d.record(1, result(2, 1), s));
        assertFalse(d.record(2, result(2, 1), s));
        assertTrue(d.record(3, result(2, 1), s)); // 第 3 轮连续无进展
    }

    @Test
    void resetsProgressWindowAfterSignatureChange() {
        TerminationDecider d = new TerminationDecider(10, 3);
        Set<String> s1 = sig("c#t0|EXCEPTION");
        Set<String> s2 = sig("c#t1|EXCEPTION");
        assertFalse(d.record(1, result(2, 1), s1));
        assertFalse(d.record(2, result(2, 1), s1));
        assertFalse(d.record(3, result(2, 1), s2)); // 签名变化重置窗口
        assertFalse(d.record(4, result(2, 1), s2));
        assertTrue(d.record(5, result(2, 1), s2)); // 变化后又连续 3 轮
    }
}

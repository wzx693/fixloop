package io.fixloop.feedback;

import io.fixloop.model.TestResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 停机判断（反馈闭环，§A.4-B 必须是纯代码，不让 LLM 自判）。
 *
 * <p>三条件任一即停：
 * <ol>
 *   <li>测试全过；</li>
 *   <li>达 {@code maxRounds}；</li>
 *   <li>连续 {@code noProgressThreshold} 轮"失败数不降 **且** 失败签名集合不变"。</li>
 * </ol>
 *
 * <p>签名 = {@code {className#testName|FailureType}} 集合。签名变化（不同失败）视为进展，不停——
 * 避免误杀多步修复的中间态。
 */
public class TerminationDecider {

    private final int maxRounds;
    private final int noProgressThreshold;
    private final List<Snapshot> history = new ArrayList<>();

    public TerminationDecider(int maxRounds, int noProgressThreshold) {
        this.maxRounds = maxRounds;
        this.noProgressThreshold = noProgressThreshold;
    }

    public boolean record(int round, TestResult result, Set<String> signature) {
        history.add(new Snapshot(result.failureCount(), Set.copyOf(signature)));
        if (result.passed()) {
            return true;
        }
        if (round >= maxRounds) {
            return true;
        }
        return noProgressStalled();
    }

    private boolean noProgressStalled() {
        if (history.size() < noProgressThreshold) {
            return false;
        }
        int start = history.size() - noProgressThreshold;
        List<Snapshot> window = history.subList(start, history.size());
        Set<String> firstSig = window.get(0).signature;
        for (Snapshot s : window) {
            if (!s.signature.equals(firstSig)) {
                return false;
            }
        }
        for (int i = 1; i < window.size(); i++) {
            if (window.get(i).failureCount < window.get(i - 1).failureCount) {
                return false;
            }
        }
        return true;
    }

    private record Snapshot(int failureCount, Set<String> signature) {
    }
}

package io.fixloop.model;

import java.util.List;

/**
 * 一次测试运行的结构化结果。
 *
 * @param passed        是否全部通过
 * @param runCount      运行的测试数
 * @param failureCount  失败数
 * @param failures      失败列表（不可变）
 * @param reportXmlPath surefire XML 报告路径
 */
public record TestResult(boolean passed, int runCount, int failureCount, List<Failure> failures, String reportXmlPath) {
    public TestResult {
        failures = failures == null ? List.of() : List.copyOf(failures);
    }
}

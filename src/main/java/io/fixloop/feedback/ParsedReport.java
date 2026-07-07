package io.fixloop.feedback;

import io.fixloop.model.Failure;

import java.util.List;

/**
 * surefire XML 解析结果。
 *
 * @param runCount     运行的测试数（testsuite 的 tests 属性）
 * @param failureCount 失败数（failures + errors 属性）
 * @param failures     失败列表（不可变）
 */
public record ParsedReport(int runCount, int failureCount, List<Failure> failures) {
    public ParsedReport {
        failures = failures == null ? List.of() : List.copyOf(failures);
    }
}

package io.fixloop.loop;

import io.fixloop.model.FixAttempt;
import io.fixloop.model.RunState;
import io.fixloop.model.TestResult;

import java.util.List;

/**
 * 一次 run 的最终结果。
 *
 * @param finalState      终态
 * @param rounds          执行轮数
 * @param attempts        修复尝试记录
 * @param finalTestResult 最后一轮测试结果
 * @param reason          终止原因
 */
public record RunResult(RunState finalState, int rounds, List<FixAttempt> attempts,
                        TestResult finalTestResult, String reason) {
}

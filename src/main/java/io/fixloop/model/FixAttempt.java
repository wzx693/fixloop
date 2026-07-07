package io.fixloop.model;

/**
 * 一轮修复尝试的记录（用于记忆与无进展检测）。
 *
 * @param round        轮次
 * @param action       本轮动作
 * @param before       动作前的 TestResult
 * @param after        动作后的 TestResult
 * @param failureDelta 失败数变化（after - before，负数表示改善）
 */
public record FixAttempt(int round, Action action, TestResult before, TestResult after, int failureDelta) {
}

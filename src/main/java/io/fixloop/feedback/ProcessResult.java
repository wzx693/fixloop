package io.fixloop.feedback;

/**
 * 进程执行结果。
 *
 * @param exitCode 退出码
 * @param stdout   标准输出
 * @param stderr   标准错误
 */
public record ProcessResult(int exitCode, String stdout, String stderr) {
}

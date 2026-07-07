package io.fixloop.model;

/**
 * 工具执行结果。
 *
 * @param success            是否成功
 * @param output             文本输出（按 SPEC §3.4 契约）
 * @param structuredResult   仅 run_tests 填充的结构化 TestResult
 */
public record ActionResult(boolean success, String output, TestResult structuredResult) {
}

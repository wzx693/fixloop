package io.fixloop.model;

/**
 * FailureClassifier 的输出：失败类型 + 源定位（可为 null）。
 *
 * @param type        分类类型
 * @param sourceFile  源文件名（可为 null，如无法定位）
 * @param lineNumber  源行号（可为 null）
 */
public record Classification(FailureType type, String sourceFile, Integer lineNumber) {
}

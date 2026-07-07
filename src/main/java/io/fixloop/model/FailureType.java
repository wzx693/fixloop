package io.fixloop.model;

/**
 * 分类后的失败类型。FailureClassifier 的输出。
 */
public enum FailureType {
    COMPILE_ERROR,
    ASSERTION_FAILURE,
    EXCEPTION,
    TIMEOUT,
    MISSING_DEPENDENCY
}

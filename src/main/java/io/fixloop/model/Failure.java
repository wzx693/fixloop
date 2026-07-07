package io.fixloop.model;

/**
 * 原始解析的失败（来自 surefire XML）。不含 type/源定位——那些是 Classification 的职责。
 *
 * @param testName    失败的测试方法名
 * @param className   测试类全限定名
 * @param message     失败消息
 * @param stackTrace  原始栈文本（可为 null，如编译错误）
 */
public record Failure(String testName, String className, String message, String stackTrace) {
}

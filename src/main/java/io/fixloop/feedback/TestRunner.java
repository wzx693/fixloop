package io.fixloop.feedback;

import io.fixloop.model.TestResult;

import java.nio.file.Path;

/**
 * 测试运行器抽象（§A.4-A：可注入 mock；预留非 Java 适配点）。
 */
public interface TestRunner {
    TestResult run(Path projectDir, String command);
}

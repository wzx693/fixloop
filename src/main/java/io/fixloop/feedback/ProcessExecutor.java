package io.fixloop.feedback;

import java.nio.file.Path;

/**
 * 进程执行器（可注入 mock 以离线测试 TestRunner）。
 */
@FunctionalInterface
public interface ProcessExecutor {
    ProcessResult execute(String command, Path workingDir);
}

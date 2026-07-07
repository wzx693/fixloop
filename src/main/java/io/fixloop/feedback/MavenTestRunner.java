package io.fixloop.feedback;

import io.fixloop.model.Failure;
import io.fixloop.model.TestResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 用 {@code mvn test} 跑被测项目，解析 surefire XML，产出 {@link TestResult}。
 *
 * <p>进程执行委托给 {@link ProcessExecutor}（可注入 mock 离线测试）。
 * 编译失败（无 surefire XML 且输出含 COMPILATION ERROR）时合成
 * {@code Failure("(compilation)", null, 输出, null)}。
 */
public class MavenTestRunner implements TestRunner {

    private final ProcessExecutor executor;
    private final FailureParser failureParser;

    public MavenTestRunner(ProcessExecutor executor, FailureParser failureParser) {
        this.executor = executor;
        this.failureParser = failureParser;
    }

    @Override
    public TestResult run(Path projectDir, String command) {
        ProcessResult pr = executor.execute(command, projectDir);
        List<Path> reports = locateReports(projectDir);

        if (reports.isEmpty()) {
            return compileFailureOrEmpty(pr, projectDir);
        }

        int runCount = 0;
        int failureCount = 0;
        List<Failure> failures = new ArrayList<>();
        String firstPath = null;
        for (Path report : reports) {
            if (firstPath == null) {
                firstPath = report.toString();
            }
            try {
                String xml = Files.readString(report);
                ParsedReport parsed = failureParser.parse(xml);
                runCount += parsed.runCount();
                failureCount += parsed.failureCount();
                failures.addAll(parsed.failures());
            } catch (IOException ignored) {
                // 跳过不可读的报告
            }
        }
        boolean passed = pr.exitCode() == 0 && failureCount == 0;
        return new TestResult(passed, runCount, failureCount, failures, firstPath);
    }

    private TestResult compileFailureOrEmpty(ProcessResult pr, Path projectDir) {
        String out = (pr.stdout() == null ? "" : pr.stdout()) + "\n" + (pr.stderr() == null ? "" : pr.stderr());
        if (out.contains("COMPILATION ERROR") || out.contains("cannot find symbol")) {
            Failure synthetic = new Failure("(compilation)", null, out, null);
            return new TestResult(false, 0, 1, List.of(synthetic), null);
        }
        boolean passed = pr.exitCode() == 0;
        return new TestResult(passed, 0, 0, List.of(), null);
    }

    private List<Path> locateReports(Path projectDir) {
        Path reportsDir = projectDir.resolve("target/surefire-reports");
        if (!Files.isDirectory(reportsDir)) {
            return List.of();
        }
        List<Path> reports = new ArrayList<>();
        try (Stream<Path> stream = Files.list(reportsDir)) {
            stream.filter(p -> p.toString().endsWith(".xml")).forEach(reports::add);
        } catch (IOException ignored) {
            // 忽略
        }
        return reports;
    }
}

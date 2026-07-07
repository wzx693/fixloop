package io.fixloop.tools;

import io.fixloop.feedback.TestRunner;
import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;
import io.fixloop.model.TestResult;

import java.nio.file.Path;

/**
 * 运行被测项目测试，委托 {@link TestRunner}。output = "Tests run: X, Failures: Y"，
 * structuredResult = {@link TestResult}。
 */
public class RunTestsTool implements Tool {

    private final TestRunner testRunner;
    private final Path projectDir;
    private final String testCommand;

    public RunTestsTool(TestRunner testRunner, Path projectDir, String testCommand) {
        this.testRunner = testRunner;
        this.projectDir = projectDir;
        this.testCommand = testCommand;
    }

    @Override
    public ActionResult execute(Action action) {
        TestResult tr = testRunner.run(projectDir, testCommand);
        String output = "Tests run: " + tr.runCount() + ", Failures: " + tr.failureCount();
        return new ActionResult(tr.passed(), output, tr);
    }
}

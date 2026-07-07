package io.fixloop.tools;

import io.fixloop.feedback.TestRunner;
import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;

import java.nio.file.Path;
import java.util.Map;

/**
 * 工具分发器（工具分发维度最低实现）。
 * 路由 {@link Action#toolName()} 到对应 {@link Tool} 执行。
 */
public class ToolDispatcher {

    private final Map<String, Tool> tools;

    public ToolDispatcher(Path projectDir, TestRunner testRunner, String testCommand) {
        this.tools = Map.of(
                "read_file", new ReadFileTool(projectDir),
                "edit_file", new EditFileTool(projectDir),
                "run_tests", new RunTestsTool(testRunner, projectDir, testCommand),
                "list_files", new ListFilesTool(projectDir),
                "grep", new GrepTool(projectDir)
        );
    }

    public ActionResult dispatch(Action action) {
        Tool tool = tools.get(action.toolName());
        if (tool == null) {
            return new ActionResult(false, "unknown tool: " + action.toolName(), null);
        }
        return tool.execute(action);
    }
}

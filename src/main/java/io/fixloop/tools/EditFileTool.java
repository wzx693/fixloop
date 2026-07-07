package io.fixloop.tools;

import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 精准替换文件中的唯一 old_string。成功 output = "replaced 1 occurrence"。
 */
public class EditFileTool implements Tool {

    private final Path projectDir;

    public EditFileTool(Path projectDir) {
        this.projectDir = projectDir;
    }

    @Override
    public ActionResult execute(Action action) {
        String path = (String) action.args().get("path");
        String oldString = (String) action.args().get("old_string");
        String newString = (String) action.args().get("new_string");
        if (oldString == null || oldString.isEmpty()) {
            return new ActionResult(false, "missing old_string", null);
        }
        try {
            Path resolved = PathGuard.resolve(projectDir, path);
            if (!Files.isRegularFile(resolved)) {
                return new ActionResult(false, "file not found: " + path, null);
            }
            String content = Files.readString(resolved);
            int first = content.indexOf(oldString);
            if (first < 0) {
                return new ActionResult(false, "old_string not found", null);
            }
            int second = content.indexOf(oldString, first + 1);
            if (second >= 0) {
                return new ActionResult(false, "old_string not unique (multiple matches)", null);
            }
            String updated = content.substring(0, first) + newString + content.substring(first + oldString.length());
            Files.writeString(resolved, updated);
            return new ActionResult(true, "replaced 1 occurrence", null);
        } catch (IllegalArgumentException e) {
            return new ActionResult(false, e.getMessage(), null);
        } catch (Exception e) {
            return new ActionResult(false, "edit error: " + e.getMessage(), null);
        }
    }
}

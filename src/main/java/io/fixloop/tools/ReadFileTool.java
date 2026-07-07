package io.fixloop.tools;

import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 读取文件内容。output = 文件内容。
 */
public class ReadFileTool implements Tool {

    private final Path projectDir;

    public ReadFileTool(Path projectDir) {
        this.projectDir = projectDir;
    }

    @Override
    public ActionResult execute(Action action) {
        String path = (String) action.args().get("path");
        try {
            Path resolved = PathGuard.resolve(projectDir, path);
            if (!Files.isRegularFile(resolved)) {
                return new ActionResult(false, "file not found: " + path, null);
            }
            return new ActionResult(true, Files.readString(resolved), null);
        } catch (IllegalArgumentException e) {
            return new ActionResult(false, e.getMessage(), null);
        } catch (Exception e) {
            return new ActionResult(false, "read error: " + e.getMessage(), null);
        }
    }
}

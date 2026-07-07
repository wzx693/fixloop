package io.fixloop.tools;

import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 按 glob 列出项目内文件。output = 换行连接的相对路径列表。
 */
public class ListFilesTool implements Tool {

    private final Path projectDir;

    public ListFilesTool(Path projectDir) {
        this.projectDir = projectDir;
    }

    @Override
    public ActionResult execute(Action action) {
        String pattern = (String) action.args().get("pattern");
        if (pattern == null || pattern.isBlank()) {
            return new ActionResult(false, "missing pattern", null);
        }
        PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
        List<String> found = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(projectDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> !isIgnored(p))
                    .forEach(p -> {
                        Path rel = projectDir.relativize(p);
                        if (matcher.matches(rel)) {
                            found.add(rel.toString().replace('\\', '/'));
                        }
                    });
        } catch (Exception e) {
            return new ActionResult(false, "list error: " + e.getMessage(), null);
        }
        if (found.isEmpty()) {
            return new ActionResult(true, "no matches", null);
        }
        return new ActionResult(true, String.join("\n", found), null);
    }

    private boolean isIgnored(Path p) {
        for (Path seg : p) {
            String s = seg.toString();
            if (s.equals("target") || s.equals(".fixloop") || s.equals(".git")) {
                return true;
            }
        }
        return false;
    }
}

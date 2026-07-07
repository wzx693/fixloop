package io.fixloop.tools;

import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 在项目文件中搜索子串。output = 换行连接的 "file:line:content"。
 */
public class GrepTool implements Tool {

    private final Path projectDir;

    public GrepTool(Path projectDir) {
        this.projectDir = projectDir;
    }

    @Override
    public ActionResult execute(Action action) {
        String pattern = (String) action.args().get("pattern");
        if (pattern == null || pattern.isBlank()) {
            return new ActionResult(false, "missing pattern", null);
        }
        List<String> matches = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(projectDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(this::isTextual)
                    .forEach(p -> {
                        try {
                            List<String> lines = Files.readAllLines(p);
                            for (int i = 0; i < lines.size(); i++) {
                                if (lines.get(i).contains(pattern)) {
                                    String rel = projectDir.relativize(p).toString().replace('\\', '/');
                                    matches.add(rel + ":" + (i + 1) + ":" + lines.get(i));
                                }
                            }
                        } catch (Exception ignored) {
                            // 跳过不可读文件
                        }
                    });
        } catch (Exception e) {
            return new ActionResult(false, "grep error: " + e.getMessage(), null);
        }
        if (matches.isEmpty()) {
            return new ActionResult(true, "no matches", null);
        }
        return new ActionResult(true, String.join("\n", matches), null);
    }

    private boolean isTextual(Path p) {
        for (Path seg : p) {
            String s = seg.toString();
            if (s.equals("target") || s.equals(".fixloop") || s.equals(".git")) {
                return false;
            }
        }
        String name = p.getFileName().toString();
        return name.endsWith(".java") || name.endsWith(".txt") || name.endsWith(".md")
                || name.endsWith(".yml") || name.endsWith(".yaml") || name.endsWith(".xml");
    }
}

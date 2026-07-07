package io.fixloop.guard;

import io.fixloop.model.Action;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.List;
import java.util.Set;

/**
 * 危险动作护栏（治理维度，§A.4-B 必须是代码）。
 *
 * <p>只允许写动作落在 {@code allowWriteGlobs} 命中的路径（默认 {@code src/main/**}）；
 * 写 {@code src/test/**}、{@code pom.xml}、项目外路径一律拦截。
 *
 * <p>路径规范化算法（SPEC §3.4）：相对路径基于 {@code projectDir} 解析 →
 * {@code Path.normalize()} → 校验 {@code startsWith(projectDir)}；不调 {@code toRealPath()}。
 * 读动作与非文件动作不触发护栏（路径边界由 ToolDispatcher 校验）。
 */
public class Guardrail {

    private static final Set<String> WRITE_TOOLS = Set.of("edit_file", "write_file");

    private final Path projectDir;
    private final List<PathMatcher> allowMatchers;

    public Guardrail(Path projectDir, List<String> allowWriteGlobs) {
        this.projectDir = projectDir.normalize();
        this.allowMatchers = allowWriteGlobs.stream()
                .map(g -> FileSystems.getDefault().getPathMatcher("glob:" + g))
                .toList();
    }

    public Decision check(Action action) {
        if (!WRITE_TOOLS.contains(action.toolName())) {
            return Decision.ALLOW;
        }
        Object pathObj = action.args().get("path");
        if (!(pathObj instanceof String path) || path.isBlank()) {
            return Decision.INTERCEPT;
        }
        Path resolved = projectDir.resolve(path).normalize();
        if (!resolved.startsWith(projectDir)) {
            return Decision.INTERCEPT;
        }
        Path relative = projectDir.relativize(resolved);
        for (PathMatcher m : allowMatchers) {
            if (m.matches(relative)) {
                return Decision.ALLOW;
            }
        }
        return Decision.INTERCEPT;
    }
}

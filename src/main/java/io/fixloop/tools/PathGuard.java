package io.fixloop.tools;

import java.nio.file.Path;

/**
 * 路径边界校验（SPEC §3.4）：相对路径基于 projectDir 解析 → normalize → startsWith 校验。
 * 不调 toRealPath()。越界抛 {@link IllegalArgumentException}。
 */
final class PathGuard {

    private PathGuard() {
    }

    static Path resolve(Path projectDir, String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("missing path");
        }
        Path resolved = projectDir.resolve(path).normalize();
        if (!resolved.startsWith(projectDir.normalize())) {
            throw new IllegalArgumentException("path escapes project: " + path);
        }
        return resolved;
    }
}

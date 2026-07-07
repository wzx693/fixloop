package io.fixloop.feedback;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.stream.Collectors;

/**
 * 用 {@link ProcessBuilder} 真正执行命令的 {@link ProcessExecutor}（生产用）。
 */
public class RealProcessExecutor implements ProcessExecutor {

    @Override
    public ProcessResult execute(String command, Path workingDir) {
        try {
            ProcessBuilder pb = new ProcessBuilder(shlex(command))
                    .directory(workingDir.toFile())
                    .redirectErrorStream(false);
            Process p = pb.start();
            String stdout = readAll(p.getInputStream());
            String stderr = readAll(p.getErrorStream());
            int code = p.waitFor();
            return new ProcessResult(code, stdout, stderr);
        } catch (Exception e) {
            return new ProcessResult(-1, "", "executor error: " + e.getMessage());
        }
    }

    private static String[] shlex(String command) {
        return command.trim().split("\\s+");
    }

    private static String readAll(java.io.InputStream is) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(is))) {
            return r.lines().collect(Collectors.joining("\n"));
        }
    }
}

package io.fixloop.guard;

import io.fixloop.model.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GuardrailTest {

    @TempDir
    Path projectDir;

    private Guardrail guardrail() {
        return new Guardrail(projectDir, List.of("src/main/**"));
    }

    private Action edit(String path) {
        return new Action("edit_file", Map.of("path", path), "{}");
    }

    private Action read(String path) {
        return new Action("read_file", Map.of("path", path), "{}");
    }

    @Test
    void allowsWriteToSrcMain() {
        assertEquals(Decision.ALLOW, guardrail().check(edit("src/main/Foo.java")));
    }

    @Test
    void allowsWriteToSrcMainSubdir() {
        assertEquals(Decision.ALLOW, guardrail().check(edit("src/main/com/x/Foo.java")));
    }

    @Test
    void interceptsWriteToSrcTest() {
        assertEquals(Decision.INTERCEPT, guardrail().check(edit("src/test/Foo.java")));
    }

    @Test
    void interceptsWriteToPomXml() {
        assertEquals(Decision.INTERCEPT, guardrail().check(edit("pom.xml")));
    }

    @Test
    void interceptsPathEscapingProject() {
        assertEquals(Decision.INTERCEPT, guardrail().check(edit("../etc/passwd")));
    }

    @Test
    void interceptsNormalizedEscapeFromSrcMain() {
        assertEquals(Decision.INTERCEPT, guardrail().check(edit("src/main/../../x")));
    }

    @Test
    void interceptsAbsolutePathOutsideProject() {
        assertEquals(Decision.INTERCEPT, guardrail().check(edit("/etc/passwd")));
    }

    @Test
    void allowsReadActionsRegardlessOfPath() {
        // 读操作不触发护栏（路径边界由 ToolDispatcher 校验）
        assertEquals(Decision.ALLOW, guardrail().check(read("src/test/Foo.java")));
    }

    @Test
    void allowsNonFileActions() {
        assertEquals(Decision.ALLOW, guardrail().check(new Action("run_tests", Map.of(), "{}")));
        assertEquals(Decision.ALLOW, guardrail().check(new Action("list_files", Map.of(), "{}")));
    }

    @Test
    void interceptsWriteMissingPathArg() {
        assertEquals(Decision.INTERCEPT, guardrail().check(new Action("edit_file", Map.of(), "{}")));
    }
}

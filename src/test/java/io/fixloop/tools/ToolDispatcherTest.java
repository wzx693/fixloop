package io.fixloop.tools;

import io.fixloop.feedback.TestRunner;
import io.fixloop.model.Action;
import io.fixloop.model.ActionResult;
import io.fixloop.model.TestResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ToolDispatcherTest {

    @TempDir
    Path projectDir;

    private ToolDispatcher dispatcher(TestRunner runner) {
        return new ToolDispatcher(projectDir, runner, "mvn test");
    }

    private Action action(String tool, Map<String, Object> args) {
        return new Action(tool, args, "{}");
    }

    @Test
    void readFileReturnsContent() throws Exception {
        Files.writeString(projectDir.resolve("Foo.java"), "hello world");
        ActionResult r = dispatcher(null).dispatch(action("read_file", Map.of("path", "Foo.java")));
        assertTrue(r.success());
        assertEquals("hello world", r.output());
    }

    @Test
    void readFileNotFoundFails() {
        ActionResult r = dispatcher(null).dispatch(action("read_file", Map.of("path", "Nope.java")));
        assertFalse(r.success());
        assertTrue(r.output().contains("not found"));
    }

    @Test
    void readFilePathEscapeFails() {
        ActionResult r = dispatcher(null).dispatch(action("read_file", Map.of("path", "../etc/passwd")));
        assertFalse(r.success());
    }

    @Test
    void editFileReplacesUniqueOccurrence() throws Exception {
        Files.writeString(projectDir.resolve("Foo.java"), "int x = 1;");
        ActionResult r = dispatcher(null).dispatch(action("edit_file",
                Map.of("path", "Foo.java", "old_string", "1", "new_string", "2")));
        assertTrue(r.success());
        assertEquals("replaced 1 occurrence", r.output());
        assertEquals("int x = 2;", Files.readString(projectDir.resolve("Foo.java")));
    }

    @Test
    void editFileOldNotFoundFails() throws Exception {
        Files.writeString(projectDir.resolve("Foo.java"), "int x = 1;");
        ActionResult r = dispatcher(null).dispatch(action("edit_file",
                Map.of("path", "Foo.java", "old_string", "ZZZ", "new_string", "2")));
        assertFalse(r.success());
        assertTrue(r.output().contains("not found"));
    }

    @Test
    void editFileNotUniqueFails() throws Exception {
        Files.writeString(projectDir.resolve("Foo.java"), "x x");
        ActionResult r = dispatcher(null).dispatch(action("edit_file",
                Map.of("path", "Foo.java", "old_string", "x", "new_string", "y")));
        assertFalse(r.success());
        assertTrue(r.output().contains("not unique") || r.output().contains("unique"));
    }

    @Test
    void runTestsDelegatesToTestRunner() {
        TestRunner stub = (dir, cmd) -> new TestResult(false, 3, 1, List.of(), "r.xml");
        ActionResult r = dispatcher(stub).dispatch(action("run_tests", Map.of()));
        assertFalse(r.success());
        assertTrue(r.output().contains("Tests run: 3"));
        assertTrue(r.output().contains("Failures: 1"));
        assertNotNull(r.structuredResult());
    }

    @Test
    void listFilesReturnsPaths() throws Exception {
        Files.createDirectories(projectDir.resolve("src/main"));
        Files.writeString(projectDir.resolve("src/main/Foo.java"), "x");
        Files.writeString(projectDir.resolve("src/main/Bar.java"), "x");
        ActionResult r = dispatcher(null).dispatch(action("list_files", Map.of("pattern", "src/main/*.java")));
        assertTrue(r.success());
        assertTrue(r.output().contains("Foo.java"));
        assertTrue(r.output().contains("Bar.java"));
    }

    @Test
    void grepReturnsFileLineContent() throws Exception {
        Files.createDirectories(projectDir.resolve("src/main"));
        Files.writeString(projectDir.resolve("src/main/Foo.java"), "line1\nfoo\nline3\n");
        ActionResult r = dispatcher(null).dispatch(action("grep", Map.of("pattern", "foo")));
        assertTrue(r.success());
        assertTrue(r.output().contains("Foo.java:2:foo"));
    }

    @Test
    void unknownToolFails() {
        ActionResult r = dispatcher(null).dispatch(action("bogus", Map.of()));
        assertFalse(r.success());
    }
}

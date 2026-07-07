package io.fixloop.web;

import io.fixloop.feedback.*;
import io.fixloop.guard.Guardrail;
import io.fixloop.guard.HitlStateMachine;
import io.fixloop.llm.MockLlm;
import io.fixloop.loop.AgentLoop;
import io.fixloop.loop.HitlResolver;
import io.fixloop.loop.RunResult;
import io.fixloop.memory.MemoryStore;
import io.fixloop.model.*;
import io.fixloop.tools.ToolDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class WebServerTest {

    private static final String RUN_TESTS = "{\"tool\":\"run_tests\",\"args\":{}}";
    private static final String EDIT_TEST = "{\"tool\":\"edit_file\",\"args\":{\"path\":\"src/test/Foo.java\",\"old_string\":\"1\",\"new_string\":\"2\"}}";

    private static TestResult passResult() {
        return new TestResult(true, 1, 0, List.of(), "r.xml");
    }

    private Function<HitlResolver, AgentLoop> loopFactory(Path projectDir, MockLlm llm, TestRunner runner) {
        return resolver -> new AgentLoop(
                llm, new io.fixloop.loop.ActionParser(),
                new Guardrail(projectDir, List.of("src/main/**")),
                new ToolDispatcher(projectDir, runner, "mvn test"),
                new FailureClassifier(), new FeedbackInjector(),
                new TerminationDecider(10, 3),
                new MemoryStore(projectDir), new HitlStateMachine(),
                resolver, 10, 2);
    }

    private void await(java.util.function.BooleanSupplier cond) {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (cond.getAsBoolean()) return;
            try { Thread.sleep(20); } catch (InterruptedException ignored) {}
        }
        fail("condition never met");
    }

    @Test
    void hitlApproveExecutesAction(@TempDir Path projectDir) throws Exception {
        Files.createDirectories(projectDir.resolve("src/test"));
        Files.writeString(projectDir.resolve("src/test/Foo.java"), "1");
        MockLlm llm = new MockLlm(List.of(EDIT_TEST, RUN_TESTS));
        TestRunner runner = (d, c) -> passResult();
        RunRegistry registry = new RunRegistry();

        String id = registry.startRun(loopFactory(projectDir, llm, runner));
        await(() -> registry.pending(id) != null);   // 护栏拦截 → 阻塞等审批
        registry.approve(id);
        await(() -> registry.result(id) != null);

        RunResult r = registry.result(id);
        assertEquals("passed", r.reason());
        assertEquals("2", Files.readString(projectDir.resolve("src/test/Foo.java"))); // 批准后执行了
    }

    @Test
    void hitlDenySkipsAction(@TempDir Path projectDir) throws Exception {
        Files.createDirectories(projectDir.resolve("src/test"));
        Files.writeString(projectDir.resolve("src/test/Foo.java"), "1");
        MockLlm llm = new MockLlm(List.of(EDIT_TEST, RUN_TESTS));
        TestRunner runner = (d, c) -> passResult();
        RunRegistry registry = new RunRegistry();

        String id = registry.startRun(loopFactory(projectDir, llm, runner));
        await(() -> registry.pending(id) != null);
        registry.deny(id);
        await(() -> registry.result(id) != null);

        RunResult r = registry.result(id);
        assertEquals("passed", r.reason());
        assertEquals("1", Files.readString(projectDir.resolve("src/test/Foo.java"))); // 拒绝→未改
    }

    @Test
    void httpSmokeStartsAndQueriesRun(@TempDir Path projectDir) throws Exception {
        MockLlm llm = new MockLlm(List.of(RUN_TESTS));
        TestRunner runner = (d, c) -> passResult();
        RunRegistry registry = new RunRegistry();
        WebServer server = new WebServer(registry, 0, loopFactory(projectDir, llm, runner));
        server.start();
        try {
            int port = server.port();
            var client = java.net.http.HttpClient.newHttpClient();
            var req = java.net.http.HttpRequest.newBuilder(
                    java.net.URI.create("http://localhost:" + port + "/api/run"))
                    .POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build();
            var resp = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            assertEquals(200, resp.statusCode());
            String id = resp.body().trim();
            assertFalse(id.isBlank());
        } finally {
            server.stop();
        }
    }
}

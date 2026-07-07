package io.fixloop.web;

import io.fixloop.config.Config;
import io.fixloop.feedback.*;
import io.fixloop.guard.Guardrail;
import io.fixloop.guard.HitlStateMachine;
import io.fixloop.llm.MockLlm;
import io.fixloop.loop.AgentLoop;
import io.fixloop.loop.ActionParser;
import io.fixloop.loop.HitlResolver;
import io.fixloop.memory.MemoryStore;
import io.fixloop.tools.ToolDispatcher;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Web 仪表盘入口（云部署用）。读 $PORT（云平台注入）或默认 7070。
 *
 * <p>无 API key 时用 MockLlm + 临时演示项目，使仪表盘可独立访问、可启动 run、可 HITL 审批。
 * 有 OPENAI_API_KEY 时可扩展为真实 LLM（见 Main.java 的接法）。
 */
public final class WebMain {

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "7070"));
        Path projectDir = Files.createTempDirectory("fixloop-demo");
        // 演示用 mock 脚本：run_tests → edit_file(src/test，触发护栏) → run_tests
        MockLlm llm = new MockLlm(java.util.List.of(
                "{\"tool\":\"run_tests\",\"args\":{}}",
                "{\"tool\":\"edit_file\",\"args\":{\"path\":\"src/test/Foo.java\",\"old_string\":\"1\",\"new_string\":\"2\"}}",
                "{\"tool\":\"run_tests\",\"args\":{}}"));
        TestRunner runner = (d, c) -> new io.fixloop.model.TestResult(true, 1, 0, java.util.List.of(), "r.xml");

        RunRegistry registry = new RunRegistry();
        WebServer server = new WebServer(registry, port, resolver -> new AgentLoop(
                llm, new ActionParser(),
                new Guardrail(projectDir, java.util.List.of("src/main/**")),
                new ToolDispatcher(projectDir, runner, "mvn test"),
                new FailureClassifier(), new FeedbackInjector(),
                new TerminationDecider(10, 3),
                new MemoryStore(projectDir), new HitlStateMachine(),
                resolver, 10, 2));

        server.start();
        System.out.println("FixLoop WebUI on http://localhost:" + server.port() + " (projectDir=" + projectDir + ")");
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        Thread.currentThread().join();
    }
}

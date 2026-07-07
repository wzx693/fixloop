package io.fixloop;

import io.fixloop.config.Config;
import io.fixloop.config.ConfigLoader;
import io.fixloop.cred.CredentialStore;
import io.fixloop.feedback.*;
import io.fixloop.guard.Guardrail;
import io.fixloop.guard.HitlStateMachine;
import io.fixloop.llm.LlmClient;
import io.fixloop.llm.MockLlm;
import io.fixloop.llm.OpenAiCompatibleClient;
import io.fixloop.loop.AgentLoop;
import io.fixloop.loop.ActionParser;
import io.fixloop.loop.HitlResolver;
import io.fixloop.loop.RunResult;
import io.fixloop.memory.MemoryStore;
import io.fixloop.tools.ToolDispatcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * FixLoop 入口。用法：java -jar fixloop.jar <projectDir> [config.yml]
 *
 * <p>无 API key 时回退到 MockLlm（演示用）；有 key 时用 OpenAI 兼容客户端。
 * HITL 默认自动批准（CLI 模式）；Web 模式见 {@code io.fixloop.web.WebServer}。
 */
public final class Main {

    public static void main(String[] args) throws Exception {
        Path projectDir = args.length > 0 ? Path.of(args[0]) : Path.of(".");
        Path configFile = args.length > 1 ? Path.of(args[1]) : projectDir.resolve("fixloop.yml");

        Config config = loadConfig(configFile);
        String apiKey = loadApiKey();

        LlmClient llm = apiKey == null
                ? new MockLlm(java.util.Collections.nCopies(10, "{\"tool\":\"run_tests\",\"args\":{}}"))
                : new OpenAiCompatibleClient(config.llm().baseUrl(), config.llm().model(), apiKey,
                OpenAiCompatibleClient.defaultHttpExecutor());

        TestRunner testRunner = new MavenTestRunner(new RealProcessExecutor(), new FailureParser());
        ToolDispatcher dispatcher = new ToolDispatcher(projectDir, testRunner, config.testCommand());
        Guardrail guardrail = new Guardrail(projectDir, config.guardrail().allow());
        HitlResolver resolver = a -> {
            System.out.println("[HITL] 自动批准危险动作：" + a.toolName() + "（CLI 模式；Web 模式请用 WebServer）");
            return true;
        };

        AgentLoop loop = new AgentLoop(
                llm, new ActionParser(), guardrail, dispatcher,
                new FailureClassifier(), new FeedbackInjector(),
                new TerminationDecider(config.maxRounds(), config.noProgressThreshold()),
                new MemoryStore(projectDir), new HitlStateMachine(),
                resolver, config.maxRounds(), 2);

        RunResult r = loop.run();
        System.out.println("=== Run 完成 ===");
        System.out.println("终态: " + r.finalState());
        System.out.println("轮数: " + r.rounds());
        System.out.println("原因: " + r.reason());
        if (r.finalTestResult() != null) {
            System.out.println("最终: 通过 " + (r.finalTestResult().runCount() - r.finalTestResult().failureCount())
                    + " / 失败 " + r.finalTestResult().failureCount());
        }
    }

    private static Config loadConfig(Path configFile) {
        ConfigLoader loader = new ConfigLoader();
        try {
            if (Files.isRegularFile(configFile)) {
                return loader.load(Files.readString(configFile));
            }
        } catch (Exception ignored) {
            // 忽略，用默认
        }
        return Config.defaults();
    }

    private static String loadApiKey() {
        // 1) 环境变量（.env 来源，明文风险见 SPEC §4）
        Optional<String> fromEnv = CredentialStore.loadFromEnv(System.getenv());
        if (fromEnv.isPresent()) {
            return fromEnv.get();
        }
        // 2) 加密文件（主密码）——CLI 下不交互录入，仅当已存在时跳过（Web 模式引导录入）
        // 此处保持简单：无 env 即无 key，回退 mock
        return null;
    }
}

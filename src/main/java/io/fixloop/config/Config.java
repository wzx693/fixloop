package io.fixloop.config;

import java.util.List;

/**
 * FixLoop 声明式配置。
 *
 * @param testCommand         被测项目的测试命令
 * @param maxRounds           主循环最大轮次
 * @param noProgressThreshold 连续多少轮无进展即停机
 * @param guardrail           护栏路径规则
 * @param llm                 LLM 供应商配置
 * @param web                 Web 仪表盘配置
 */
public record Config(
        String testCommand,
        int maxRounds,
        int noProgressThreshold,
        Guardrail guardrail,
        Llm llm,
        Web web
) {
    public record Guardrail(List<String> allow, List<String> intercept) {
    }

    public record Llm(String baseUrl, String model) {
    }

    public record Web(int port) {
    }

    public static Config defaults() {
        return new Config(
                "mvn test",
                10,
                3,
                new Guardrail(List.of("src/main/**"), List.of("src/test/**", "pom.xml")),
                new Llm("https://api.openai.com/v1", "gpt-4o-mini"),
                new Web(7070)
        );
    }
}

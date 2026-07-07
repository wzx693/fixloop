package io.fixloop.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigLoaderTest {

    private final ConfigLoader loader = new ConfigLoader();

    @Test
    void loadsFullConfig() {
        String yaml = """
                testCommand: "mvn -pl core test"
                maxRounds: 7
                noProgressThreshold: 2
                guardrail:
                  allow: ["src/main/**"]
                  intercept: ["src/test/**", "pom.xml", "build.gradle"]
                llm:
                  baseUrl: "https://api.deepseek.com/v1"
                  model: "deepseek-chat"
                web:
                  port: 8080
                """;
        Config c = loader.load(yaml);
        assertEquals("mvn -pl core test", c.testCommand());
        assertEquals(7, c.maxRounds());
        assertEquals(2, c.noProgressThreshold());
        assertEquals(List.of("src/main/**"), c.guardrail().allow());
        assertEquals("https://api.deepseek.com/v1", c.llm().baseUrl());
        assertEquals("deepseek-chat", c.llm().model());
        assertEquals(8080, c.web().port());
    }

    @Test
    void emptyYamlReturnsDefaults() {
        Config c = loader.load("");
        Config d = Config.defaults();
        assertEquals(d.testCommand(), c.testCommand());
        assertEquals(d.maxRounds(), c.maxRounds());
        assertEquals(d.noProgressThreshold(), c.noProgressThreshold());
        assertEquals(d.guardrail().allow(), c.guardrail().allow());
        assertEquals(d.llm().model(), c.llm().model());
        assertEquals(d.web().port(), c.web().port());
    }

    @Test
    void missingFieldsUseDefaults() {
        String yaml = """
                testCommand: "gradle test"
                """;
        Config c = loader.load(yaml);
        assertEquals("gradle test", c.testCommand());
        // 其余用默认
        assertEquals(Config.defaults().maxRounds(), c.maxRounds());
        assertEquals(Config.defaults().noProgressThreshold(), c.noProgressThreshold());
        assertEquals(Config.defaults().guardrail().allow(), c.guardrail().allow());
        assertEquals(Config.defaults().llm().model(), c.llm().model());
    }

    @Test
    void nullYamlReturnsDefaults() {
        Config c = loader.load(null);
        assertEquals(Config.defaults().testCommand(), c.testCommand());
    }
}

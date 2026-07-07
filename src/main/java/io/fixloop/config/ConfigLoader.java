package io.fixloop.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * 从 YAML 文本加载 {@link Config}，缺字段用 {@link Config#defaults()} 兜底。
 */
public class ConfigLoader {

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());

    public Config load(String yaml) {
        Config defaults = Config.defaults();
        if (yaml == null || yaml.isBlank()) {
            return defaults;
        }
        try {
            JsonNode root = mapper.readTree(yaml);
            if (root == null || root.isNull()) {
                return defaults;
            }
            return new Config(
                    text(root, "testCommand", defaults.testCommand()),
                    intVal(root, "maxRounds", defaults.maxRounds()),
                    intVal(root, "noProgressThreshold", defaults.noProgressThreshold()),
                    guardrail(root, defaults.guardrail()),
                    llm(root, defaults.llm()),
                    web(root, defaults.web())
            );
        } catch (Exception e) {
            return defaults;
        }
    }

    private static String text(JsonNode root, String field, String def) {
        JsonNode n = root.get(field);
        return n == null || n.isNull() ? def : n.asText();
    }

    private static int intVal(JsonNode root, String field, int def) {
        JsonNode n = root.get(field);
        if (n == null || n.isNull()) {
            return def;
        }
        try {
            return n.asInt();
        } catch (Exception ex) {
            return def;
        }
    }

    private static Config.Guardrail guardrail(JsonNode root, Config.Guardrail def) {
        JsonNode n = root.get("guardrail");
        if (n == null || n.isNull()) {
            return def;
        }
        return new Config.Guardrail(
                stringList(n.get("allow"), def.allow()),
                stringList(n.get("intercept"), def.intercept())
        );
    }

    private static Config.Llm llm(JsonNode root, Config.Llm def) {
        JsonNode n = root.get("llm");
        if (n == null || n.isNull()) {
            return def;
        }
        return new Config.Llm(text(n, "baseUrl", def.baseUrl()), text(n, "model", def.model()));
    }

    private static Config.Web web(JsonNode root, Config.Web def) {
        JsonNode n = root.get("web");
        if (n == null || n.isNull()) {
            return def;
        }
        return new Config.Web(intVal(n, "port", def.port()));
    }

    private static List<String> stringList(JsonNode node, List<String> def) {
        if (node == null || node.isNull() || !node.isArray()) {
            return def;
        }
        return StreamSupport.stream(node.spliterator(), false)
                .map(JsonNode::asText)
                .collect(Collectors.toList());
    }
}

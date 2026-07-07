package io.fixloop.loop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.fixloop.model.Action;

import java.util.Map;
import java.util.Set;

/**
 * 解析 LLM 返回的 JSON 动作协议 {"tool":..,"args":{..}} 为 {@link Action}。
 *
 * <p>仅做结构校验：tool 必须是字符串且在已知工具集；args 必须是对象。
 * 工具特定的必填参数校验由 ToolDispatcher 在执行时完成。
 * 多余字段忽略。
 */
public class ActionParser {

    private static final Set<String> KNOWN_TOOLS = Set.of(
            "read_file", "edit_file", "run_tests", "list_files", "grep"
    );

    private final ObjectMapper mapper = new ObjectMapper();

    public Action parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new MalformedActionException("empty LLM response");
        }
        JsonNode root;
        try {
            root = mapper.readTree(raw);
        } catch (Exception e) {
            throw new MalformedActionException("not valid JSON: " + e.getMessage(), e);
        }
        if (!root.isObject()) {
            throw new MalformedActionException("expected JSON object, got " + root.getNodeType());
        }
        JsonNode toolNode = root.get("tool");
        if (toolNode == null || !toolNode.isTextual()) {
            throw new MalformedActionException("missing or non-string 'tool' field");
        }
        String tool = toolNode.asText();
        if (!KNOWN_TOOLS.contains(tool)) {
            throw new MalformedActionException("unknown tool: " + tool);
        }
        JsonNode argsNode = root.get("args");
        if (argsNode == null || !argsNode.isObject()) {
            throw new MalformedActionException("missing or non-object 'args' field");
        }
        Map<String, Object> args = mapper.convertValue(argsNode, Map.class);
        return new Action(tool, args, raw);
    }
}

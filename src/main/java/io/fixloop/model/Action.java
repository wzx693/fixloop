package io.fixloop.model;

import java.util.Map;

/**
 * LLM 返回的、经 ActionParser 解析后的动作。
 *
 * @param toolName 工具名（必须在预定义集）
 * @param args     参数映射
 * @param rawJson  原始 JSON 文本（用于日志/回灌）
 */
public record Action(String toolName, Map<String, Object> args, String rawJson) {
}

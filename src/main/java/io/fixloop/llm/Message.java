package io.fixloop.llm;

/**
 * 对话消息。
 *
 * @param role    角色（system/user/assistant）
 * @param content 文本内容
 */
public record Message(String role, String content) {
}

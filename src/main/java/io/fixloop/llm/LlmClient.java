package io.fixloop.llm;

import java.util.List;

/**
 * LLM 抽象层（§A.4-A：可注入 mock）。
 * 职责仅限"调用与返回原始文本"——不做动作解析、不做治理。
 */
public interface LlmClient {

    /**
     * 单次对话补全。
     *
     * @param messages 上下文消息列表
     * @return LLM 原始响应文本（期望是 JSON 动作字符串）
     * @throws LlmException 网络/鉴权/供应商错误
     */
    String complete(List<Message> messages);
}

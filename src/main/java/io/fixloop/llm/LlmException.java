package io.fixloop.llm;

/**
 * LLM 调用异常（网络/鉴权/供应商错误）。
 */
public class LlmException extends RuntimeException {
    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}

package io.fixloop.loop;

/**
 * LLM 输出无法解析为合法动作时抛出。
 */
public class MalformedActionException extends RuntimeException {
    public MalformedActionException(String message) {
        super(message);
    }

    public MalformedActionException(String message, Throwable cause) {
        super(message, cause);
    }
}

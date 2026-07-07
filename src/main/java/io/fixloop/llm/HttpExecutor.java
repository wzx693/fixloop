package io.fixloop.llm;

import java.util.Map;

/**
 * HTTP POST 执行器（可注入 mock 以离线测试 OpenAiCompatibleClient）。
 */
@FunctionalInterface
public interface HttpExecutor {
    String post(String url, String jsonBody, Map<String, String> headers);
}

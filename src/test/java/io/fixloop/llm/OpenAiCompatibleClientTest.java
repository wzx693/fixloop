package io.fixloop.llm;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OpenAiCompatibleClientTest {

    @Test
    void parsesContentFromChatCompletionResponse() {
        String responseJson = """
                {"id":"chatcmpl-1","choices":[{"index":0,"message":{"role":"assistant","content":"{\\"tool\\":\\"run_tests\\",\\"args\\":{}}"}}]}
                """;
        HttpExecutor http = (url, body, headers) -> responseJson;
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(
                "https://api.openai.com/v1", "gpt-4o-mini", "sk-test", http);

        String content = client.complete(List.of(new Message("user", "fix it")));

        assertEquals("{\"tool\":\"run_tests\",\"args\":{}}", content);
    }

    @Test
    void sendsAuthorizationBearerAndModelInRequest() {
        String[] captured = new String[3];
        HttpExecutor http = (url, body, headers) -> {
            captured[0] = url;
            captured[1] = body;
            captured[2] = headers.get("Authorization");
            return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}";
        };
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(
                "https://api.deepseek.com/v1", "deepseek-chat", "sk-secret", http);

        client.complete(List.of(new Message("user", "hi")));

        assertTrue(captured[0].endsWith("/chat/completions"));
        assertTrue(captured[2].startsWith("Bearer "));
        assertTrue(captured[2].contains("sk-secret"));
        assertTrue(captured[1].contains("\"model\":\"deepseek-chat\""));
        assertTrue(captured[1].contains("\"hi\""));
    }

    @Test
    void throwsLlmExceptionOnHttpError() {
        HttpExecutor http = (url, body, headers) -> {
            throw new RuntimeException("401 unauthorized");
        };
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(
                "https://api.openai.com/v1", "gpt-4o-mini", "sk-bad", http);

        assertThrows(LlmException.class, () -> client.complete(List.of(new Message("user", "x"))));
    }

    @Test
    void throwsLlmExceptionOnMalformedResponse() {
        HttpExecutor http = (url, body, headers) -> "not json";
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(
                "https://api.openai.com/v1", "gpt-4o-mini", "sk-test", http);

        assertThrows(LlmException.class, () -> client.complete(List.of(new Message("user", "x"))));
    }
}

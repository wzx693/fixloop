package io.fixloop.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容端点的真实适配器（§A.4-A：只用单次对话补全 API，不碰 agent 编排框架）。
 *
 * <p>HTTP 执行委托给 {@link HttpExecutor}（可注入 mock 离线测试）；
 * 生产构造时用 {@link #defaultHttpExecutor()}（JDK HttpClient）。
 * key 从构造注入，绝不进日志。
 */
public class OpenAiCompatibleClient implements LlmClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String baseUrl;
    private final String model;
    private final String apiKey;
    private final HttpExecutor http;

    public OpenAiCompatibleClient(String baseUrl, String model, String apiKey, HttpExecutor http) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.model = model;
        this.apiKey = apiKey;
        this.http = http;
    }

    @Override
    public String complete(List<Message> messages) {
        String body = buildBody(messages);
        String url = baseUrl + "/chat/completions";
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + apiKey,
                "Content-Type", "application/json"
        );
        String response;
        try {
            response = http.post(url, body, headers);
        } catch (Exception e) {
            throw new LlmException("HTTP call failed: " + e.getMessage(), e);
        }
        try {
            JsonNode root = MAPPER.readTree(response);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().isEmpty()) {
                throw new LlmException("no content in response: " + response);
            }
            return content.asText();
        } catch (LlmException e) {
            throw e;
        } catch (Exception e) {
            throw new LlmException("malformed response: " + e.getMessage(), e);
        }
    }

    private String buildBody(List<Message> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"model\":\"").append(escape(model)).append("\",\"messages\":[");
        for (int i = 0; i < messages.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            Message m = messages.get(i);
            sb.append("{\"role\":\"").append(escape(m.role())).append("\",\"content\":\"")
                    .append(escape(m.content())).append("\"}");
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    public static HttpExecutor defaultHttpExecutor() {
        HttpClient client = HttpClient.newHttpClient();
        return (url, body, headers) -> {
            HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            headers.forEach(req::header);
            try {
                HttpResponse<String> resp = client.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() >= 400) {
                    throw new RuntimeException("HTTP " + resp.statusCode() + ": " + resp.body());
                }
                return resp.body();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException(e.getMessage(), e);
            }
        };
    }
}

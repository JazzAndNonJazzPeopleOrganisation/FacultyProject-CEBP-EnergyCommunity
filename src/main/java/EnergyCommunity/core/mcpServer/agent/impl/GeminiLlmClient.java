package EnergyCommunity.core.mcpServer.agent.impl;

import EnergyCommunity.core.mcpServer.agent.LlmClientContract;
import EnergyCommunity.core.mcpServer.agent.model.LlmMessage;
import EnergyCommunity.core.mcpServer.agent.model.LlmResponse;
import EnergyCommunity.core.mcpServer.agent.model.LlmToolCall;
import EnergyCommunity.core.mcpServer.protocol.McpTool;
import EnergyCommunity.core.mcpServer.protocol.McpToolSchema;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * External LLM client integrating with the <b>Google Gemini API (Free Tier)</b>
 * using native Gemini Function Calling ({@code functionDeclarations} / {@code functionCall} / {@code functionResponse}).
 */
public class GeminiLlmClient implements LlmClientContract {

    public static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final HttpClient httpClient;

    public GeminiLlmClient(String apiKey) {
        this(apiKey, DEFAULT_MODEL, DEFAULT_BASE_URL, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    public GeminiLlmClient(String apiKey, String model) {
        this(apiKey, model, DEFAULT_BASE_URL, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    public GeminiLlmClient(String apiKey, String model, String baseUrl, HttpClient httpClient) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("Gemini API key must not be blank");
        }
        this.apiKey = apiKey.trim();
        this.model = (model == null || model.isBlank()) ? DEFAULT_MODEL : model.trim();
        this.baseUrl = (baseUrl == null || baseUrl.isBlank()) ? DEFAULT_BASE_URL : baseUrl.trim();
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
    }

    @Override
    public LlmResponse generateWithTools(List<LlmMessage> messages, List<McpTool> availableTools) {
        String url = baseUrl + URLEncoder.encode(model, StandardCharsets.UTF_8)
                + ":generateContent?key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(McpJsonMapper.toJson(buildPayload(messages, availableTools))))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Gemini API returned HTTP " + response.statusCode() + ": " + response.body());
            }
            return parseResponse(response.body());
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Gemini API request failed: " + e.getMessage(), e);
        }
    }

    private Map<String, Object> buildPayload(List<LlmMessage> messages, List<McpTool> availableTools) {
        Map<String, Object> payload = new LinkedHashMap<>();
        List<Map<String, Object>> contents = new ArrayList<>();
        StringBuilder systemText = new StringBuilder();
        List<Map<String, Object>> pendingToolParts = new ArrayList<>();

        for (LlmMessage msg : messages) {
            if ("system".equals(msg.role())) {
                if (!systemText.isEmpty()) systemText.append("\n");
                systemText.append(msg.content());
                continue;
            }
            if ("tool".equals(msg.role())) {
                String toolName = extractToolName(msg.toolCallId());
                Object parsed;
                try {
                    parsed = McpJsonMapper.parseTree(msg.content());
                } catch (Exception e) {
                    parsed = Map.of("text", msg.content());
                }
                pendingToolParts.add(Map.of("functionResponse", Map.of("name", toolName, "response", Map.of("result", parsed))));
                continue;
            }
            if (!pendingToolParts.isEmpty()) {
                contents.add(Map.of("role", "user", "parts", new ArrayList<>(pendingToolParts)));
                pendingToolParts.clear();
            }
            if ("user".equals(msg.role())) {
                contents.add(Map.of("role", "user", "parts", List.of(Map.of("text", msg.content()))));
            } else if ("assistant_tool_call".equals(msg.role())) {
                List<Map<String, Object>> parts = new ArrayList<>();
                try {
                    List<LlmToolCall> calls = McpJsonMapper.instance().readValue(msg.content(), new TypeReference<>() {});
                    for (LlmToolCall call : calls) {
                        parts.add(Map.of("functionCall", Map.of("name", call.toolName(),
                                "args", call.arguments() != null ? call.arguments() : Map.of())));
                    }
                } catch (Exception e) {
                    parts.add(Map.of("text", msg.content()));
                }
                contents.add(Map.of("role", "model", "parts", parts));
            } else if ("assistant".equals(msg.role())) {
                contents.add(Map.of("role", "model", "parts", List.of(Map.of("text", msg.content()))));
            }
        }
        if (!pendingToolParts.isEmpty()) {
            contents.add(Map.of("role", "user", "parts", pendingToolParts));
        }

        if (!systemText.isEmpty()) {
            payload.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemText.toString()))));
        }
        payload.put("contents", contents);

        if (availableTools != null && !availableTools.isEmpty()) {
            List<Map<String, Object>> declarations = new ArrayList<>();
            for (McpTool tool : availableTools) {
                McpToolSchema schema = tool.getInputSchema();
                Map<String, Object> params = new LinkedHashMap<>();
                params.put("type", "OBJECT");
                params.put("properties", convertSchemaMap(schema.properties()));
                if (schema.required() != null && !schema.required().isEmpty()) {
                    params.put("required", schema.required());
                }
                declarations.add(Map.of("name", tool.getName(), "description", tool.getDescription(), "parameters", params));
            }
            payload.put("tools", List.of(Map.of("functionDeclarations", declarations)));
        }
        return payload;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> convertSchemaMap(Map<String, ?> source) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (source == null) return out;
        source.forEach((k, v) -> {
            if ("type".equals(k) && v instanceof String s) {
                out.put(k, s.toUpperCase());
            } else if (v instanceof Map<?, ?> nested) {
                out.put(k, convertSchemaMap((Map<String, ?>) nested));
            } else {
                out.put(k, v);
            }
        });
        return out;
    }

    private LlmResponse parseResponse(String json) {
        JsonNode candidates = McpJsonMapper.parseTree(json).path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw new IllegalStateException("Gemini API returned no candidates");
        }
        StringBuilder text = new StringBuilder();
        List<LlmToolCall> calls = new ArrayList<>();
        for (JsonNode part : candidates.get(0).path("content").path("parts")) {
            if (part.hasNonNull("text")) {
                if (!text.isEmpty()) text.append("\n");
                text.append(part.get("text").asText());
            }
            if (part.hasNonNull("functionCall")) {
                JsonNode fn = part.get("functionCall");
                Map<String, Object> args = fn.has("args") && fn.get("args").isObject()
                        ? McpJsonMapper.toMap(fn.get("args")) : Map.of();
                calls.add(new LlmToolCall("gemini-" + UUID.randomUUID().toString().substring(0, 8), fn.path("name").asText(), args));
            }
        }
        return new LlmResponse(text.toString().trim(), List.copyOf(calls));
    }

    private String extractToolName(String compositeId) {
        if (compositeId == null || compositeId.isBlank()) return "unknown_tool";
        int sep = compositeId.indexOf("::");
        return sep > 0 ? compositeId.substring(0, sep) : compositeId;
    }
}

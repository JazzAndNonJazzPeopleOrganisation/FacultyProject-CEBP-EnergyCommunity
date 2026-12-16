package EnergyCommunity.core.mcpServer;

import EnergyCommunity.core.mcpServer.agent.impl.GeminiLlmClient;

import java.time.LocalTime;

/**
 * Environment-driven runtime configuration for the Remote MCP Server and
 * Scheduled Agentic AI.
 */
public record McpServerConfig(
        String host,
        int port,
        boolean demoMode,
        String telemetryBaseUrl,
        String coreBaseUrl,
        String coreProposalsUrl,
        String geminiApiKey,
        String geminiModel,
        LocalTime nightlyTriggerTime) {
    public static McpServerConfig fromEnvironment() {
        String host = envOrDefault("MCP_SERVER_HOST", "0.0.0.0");
        int port = parseIntOrDefault(System.getenv("MCP_SERVER_PORT"), 8090);
        String rawTelemetryUrl = System.getenv("TELEMETRY_BASE_URL");
        boolean demoMode = parseBoolOrDefault(System.getenv("MCP_DEMO_MODE"),
                rawTelemetryUrl == null || rawTelemetryUrl.isBlank());
        String telemetryUrl = envOrDefault("TELEMETRY_BASE_URL", "http://localhost:8080");
        String coreUrl = envOrDefault("CORE_BASE_URL", "http://localhost:8080");
        String coreProposalsUrl = envOrDefault("CORE_PROPOSALS_URL", "http://localhost:8080/api/v1/proposals");
        String geminiKey = System.getenv("GEMINI_API_KEY");
        String geminiModel = envOrDefault("GEMINI_MODEL", GeminiLlmClient.DEFAULT_MODEL);
        LocalTime nightlyTime = parseTimeOrDefault(System.getenv("AGENT_NIGHTLY_TIME"), LocalTime.of(20, 0));

        return new McpServerConfig(host, port, demoMode, telemetryUrl, coreUrl, coreProposalsUrl,
                geminiKey, geminiModel, nightlyTime);
    }

    public static McpServerConfig forLocalDemo(int port) {
        return new McpServerConfig("127.0.0.1", port, true, null, null, null,
                null, GeminiLlmClient.DEFAULT_MODEL, LocalTime.of(20, 0));
    }

    private static String envOrDefault(String key, String fallback) {
        String val = System.getenv(key);
        return (val != null && !val.isBlank()) ? val.trim() : fallback;
    }

    private static int parseIntOrDefault(String raw, int fallback) {
        try {
            return (raw == null || raw.isBlank()) ? fallback : Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean parseBoolOrDefault(String raw, boolean fallback) {
        return (raw == null || raw.isBlank()) ? fallback : Boolean.parseBoolean(raw.trim());
    }

    private static LocalTime parseTimeOrDefault(String raw, LocalTime fallback) {
        try {
            return (raw == null || raw.isBlank()) ? fallback : LocalTime.parse(raw.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}

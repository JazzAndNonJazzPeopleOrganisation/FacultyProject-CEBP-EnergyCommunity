package EnergyCommunity.core.mcpServer.agent.impl;

import EnergyCommunity.core.mcpServer.agent.LlmClientContract;
import EnergyCommunity.core.mcpServer.agent.model.LlmMessage;
import EnergyCommunity.core.mcpServer.agent.model.LlmResponse;
import EnergyCommunity.core.mcpServer.protocol.McpTool;

import java.util.List;
import java.util.Objects;

/**
 * Decorator around an external {@link LlmClientContract} (e.g. Google Gemini Free Tier)
 * that transparently falls back to a deterministic {@link LlmClientContract} on rate limits or outages.
 */
public class ResilientLlmClient implements LlmClientContract {

    private final LlmClientContract primary;
    private final LlmClientContract fallback;

    public ResilientLlmClient(LlmClientContract primary, LlmClientContract fallback) {
        this.primary = Objects.requireNonNull(primary, "primary LlmClient must not be null");
        this.fallback = Objects.requireNonNull(fallback, "fallback LlmClient must not be null");
    }

    @Override
    public LlmResponse generateWithTools(List<LlmMessage> messages, List<McpTool> availableTools) {
        try {
            return primary.generateWithTools(messages, availableTools);
        } catch (Exception e) {
            System.err.println("[MCP Agent] Primary LLM failed (" + e.getMessage() + "); falling back to heuristic engine.");
            return fallback.generateWithTools(messages, availableTools);
        }
    }
}

package EnergyCommunity.core.mcpServer.port.impl;

import EnergyCommunity.core.mcpServer.port.ProposalStoreContract;
import EnergyCommunity.core.mcpServer.port.ProposalSubmissionPort;
import EnergyCommunity.core.mcpServer.tools.model.BatteryActionPlan;
import EnergyCommunity.core.mcpServer.tools.model.BatteryProposal;
import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Remote HTTP adapter implementing {@link ProposalSubmissionPort}.
 * Forwards {@code PENDING} proposals via HTTP POST to Core Energy Service when configured
 * (respecting Single Source of Truth), falling back to {@link ProposalStoreContract} in standalone mode.
 */
public class HttpProposalSubmissionAdapter implements ProposalSubmissionPort {

    private final String coreProposalsEndpointUrl;
    private final ProposalStoreContract fallbackStore;
    private final HttpClient httpClient;

    public HttpProposalSubmissionAdapter(String coreProposalsEndpointUrl, ProposalStoreContract fallbackStore) {
        this(coreProposalsEndpointUrl, fallbackStore, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    public HttpProposalSubmissionAdapter(String coreProposalsEndpointUrl,
                                         ProposalStoreContract fallbackStore,
                                         HttpClient httpClient) {
        this.coreProposalsEndpointUrl = (coreProposalsEndpointUrl != null && !coreProposalsEndpointUrl.isBlank())
                ? coreProposalsEndpointUrl.trim() : null;
        this.fallbackStore = Objects.requireNonNull(fallbackStore, "fallbackStore must not be null");
        this.httpClient = httpClient;
    }

    @Override
    public BatteryProposal submitProposal(String userId, BatteryActionPlan plan) {
        if (coreProposalsEndpointUrl != null) {
            try {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("userId", userId);
                body.put("houseId", plan.houseId());
                body.put("actionType", plan.actionType().name());
                body.put("sellPercent", plan.batteryPercentage());
                body.put("batteryPercentage", plan.batteryPercentage());
                body.put("executeAt", plan.executeAt().toString());
                body.put("estimatedProfit", plan.estimatedProfitEur());
                body.put("description", plan.description());
                body.put("reasoning", plan.reasoning());

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(coreProposalsEndpointUrl))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(McpJsonMapper.toJson(body)))
                        .build();

                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    return parseRemoteProposal(resp.body(), userId, plan);
                }
                System.err.println("[MCP] Remote Core proposals endpoint returned HTTP " + resp.statusCode() + "; using local fallback.");
            } catch (Exception e) {
                System.err.println("[MCP] Remote Core proposals endpoint unreachable (" + e.getMessage() + "); using local fallback.");
            }
        }
        return fallbackStore.submitProposal(userId, plan);
    }

    private BatteryProposal parseRemoteProposal(String json, String userId, BatteryActionPlan plan) {
        JsonNode root = McpJsonMapper.parseTree(json);
        String id = root.hasNonNull("id") ? root.get("id").asText() : "remote-" + System.currentTimeMillis();
        String houseId = root.hasNonNull("houseId") ? root.get("houseId").asText() : plan.houseId();
        ProposalStatus status = ProposalStatus.PENDING;
        if (root.hasNonNull("status")) {
            try {
                status = ProposalStatus.valueOf(root.get("status").asText().toUpperCase());
            } catch (IllegalArgumentException ignored) {
            }
        }
        Instant createdAt = Instant.now();
        if (root.hasNonNull("createdAt")) {
            try {
                createdAt = Instant.parse(root.get("createdAt").asText());
            } catch (Exception ignored) {
            }
        }
        return new BatteryProposal(id, userId, houseId, plan.description(), plan.reasoning(), plan.actionType(),
                plan.batteryPercentage(), plan.executeAt(), plan.estimatedProfitEur(), status, createdAt);
    }
}

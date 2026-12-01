package EnergyCommunity.core.mcpServer.agent.impl;

import EnergyCommunity.core.mcpServer.agent.EnergyOptimizationAgentContract;
import EnergyCommunity.core.mcpServer.agent.LlmClientContract;
import EnergyCommunity.core.mcpServer.agent.model.LlmMessage;
import EnergyCommunity.core.mcpServer.agent.model.LlmResponse;
import EnergyCommunity.core.mcpServer.agent.model.LlmToolCall;
import EnergyCommunity.core.mcpServer.agent.model.OptimizationRunReport;
import EnergyCommunity.core.mcpServer.port.HouseStatusQueryPort;
import EnergyCommunity.core.mcpServer.protocol.McpServerContract;
import EnergyCommunity.core.mcpServer.protocol.McpTool;
import EnergyCommunity.core.mcpServer.protocol.McpToolCallRequest;
import EnergyCommunity.core.mcpServer.protocol.McpToolResult;
import EnergyCommunity.core.mcpServer.tools.ProposeBatteryScheduleToolContract;
import EnergyCommunity.core.mcpServer.tools.model.BatteryProposal;
import EnergyCommunity.core.mcpServer.tools.model.ProposalSubmissionResult;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Autonomous Agentic AI orchestrator implementing {@link EnergyOptimizationAgentContract}.
 * Discovers MCP tools dynamically from {@link McpServerContract}, drives a multi-step LLM
 * tool-calling loop ({@code get_house_status} -> {@code get_forecasts} -> {@code propose_battery_schedule}),
 * and produces a structured {@link OptimizationRunReport}.
 */
public class EnergyOptimizationAgent implements EnergyOptimizationAgentContract {

    private static final int DEFAULT_MAX_ITERATIONS = 8;
    private static final String SYSTEM_PROMPT = """
            You are an autonomous Energy Community Battery Optimization Agent.
            Workflow:
            1. Call `get_house_status` for the target `user_id`.
            2. Call `get_forecasts` using the household's latitude and longitude.
            3. Apply domain rules:
               - If `evApproachingHome` is true, NEVER sell to grid; propose `HOLD_FOR_EV`.
               - Keep at least a 20% battery safety reserve.
               - If battery >= 60% and peak evening tariff >= 0.30 EUR/kWh, propose `SELL_TO_GRID` at the highest-price hour.
               - If battery < 35% and off-peak tariff <= 0.18 EUR/kWh, propose `CHARGE_FROM_GRID` at the cheapest hour.
               - Otherwise propose `CHARGE_FROM_SOLAR` at peak solar irradiance.
            4. Call `propose_battery_schedule` with ISO-8601 `execute_at`, profit estimate, description, and reasoning.
            5. Return a concise English summary.
            """;

    private final McpServerContract mcpServer;
    private final LlmClientContract llmClient;
    private final HouseStatusQueryPort houseStatusQueryPort;
    private final int maxIterations;

    public EnergyOptimizationAgent(McpServerContract mcpServer,
                                   LlmClientContract llmClient,
                                   HouseStatusQueryPort houseStatusQueryPort) {
        this(mcpServer, llmClient, houseStatusQueryPort, DEFAULT_MAX_ITERATIONS);
    }

    public EnergyOptimizationAgent(McpServerContract mcpServer,
                                   LlmClientContract llmClient,
                                   HouseStatusQueryPort houseStatusQueryPort,
                                   int maxIterations) {
        this.mcpServer = Objects.requireNonNull(mcpServer, "mcpServer must not be null");
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient must not be null");
        this.houseStatusQueryPort = Objects.requireNonNull(houseStatusQueryPort, "houseStatusQueryPort must not be null");
        this.maxIterations = Math.max(3, maxIterations);
    }

    @Override
    public OptimizationRunReport optimizeEnergyForUser(String userId) {
        if (userId == null || userId.isBlank()) {
            return new OptimizationRunReport(userId, Instant.now(), false, List.of(), null,
                    "Optimization aborted: userId must not be blank.");
        }

        String trimmedId = userId.trim();
        System.out.println("[MCP Agent] Starting energy optimization for user_id=" + trimmedId);

        List<McpTool> availableTools = mcpServer.listTools();
        List<LlmMessage> messages = new ArrayList<>();
        messages.add(LlmMessage.system(SYSTEM_PROMPT));
        messages.add(LlmMessage.user("Optimize tomorrow's battery schedule for user_id=" + trimmedId
                + " using the available MCP tools and submit a PENDING proposal."));

        List<String> invokedTools = new ArrayList<>();
        BatteryProposal generatedProposal = null;
        String finalSummary = "";

        try {
            for (int step = 1; step <= maxIterations; step++) {
                LlmResponse response = llmClient.generateWithTools(List.copyOf(messages), availableTools);
                if (response == null) {
                    finalSummary = "LLM returned an empty response on iteration " + step;
                    break;
                }
                if (!response.hasToolCalls()) {
                    finalSummary = (response.assistantText() != null && !response.assistantText().isBlank())
                            ? response.assistantText() : "Optimization workflow finished.";
                    break;
                }

                messages.add(new LlmMessage("assistant_tool_call", McpJsonMapper.toJson(response.toolCalls()), null));
                for (LlmToolCall call : response.toolCalls()) {
                    String toolName = call.toolName();
                    String callId = (call.callId() != null && !call.callId().isBlank())
                            ? call.callId() : "call-" + step + "-" + invokedTools.size();
                    invokedTools.add(toolName);
                    System.out.println("[MCP Agent] Invoking MCP tool '" + toolName + "' for user_id=" + trimmedId);

                    McpToolResult result = mcpServer.callTool(new McpToolCallRequest(callId, toolName, call.arguments()));
                    messages.add(LlmMessage.toolResult(toolName + "::" + callId,
                            result.contentJson() != null ? result.contentJson() : ""));

                    if (ProposeBatteryScheduleToolContract.TOOL_NAME.equals(toolName) && !result.isError()) {
                        BatteryProposal extracted = extractProposal(result);
                        if (extracted != null) {
                            generatedProposal = extracted;
                        }
                    }
                }
            }

            if (finalSummary.isBlank()) {
                finalSummary = generatedProposal != null
                        ? "Created pending proposal " + generatedProposal.id() + ": " + generatedProposal.description()
                        : "Agent reached max iterations (" + maxIterations + ") without generating a proposal.";
            }

            boolean success = generatedProposal != null;
            System.out.println("[MCP Agent] Finished user_id=" + trimmedId + " | success=" + success + " | tools=" + invokedTools);
            return new OptimizationRunReport(trimmedId, Instant.now(), success, List.copyOf(invokedTools), generatedProposal, finalSummary);
        } catch (Exception e) {
            String err = "Optimization failed for user_id=" + trimmedId + ": " + e.getMessage();
            System.err.println("[MCP Agent] " + err);
            return new OptimizationRunReport(trimmedId, Instant.now(), false, List.copyOf(invokedTools), generatedProposal, err);
        }
    }

    @Override
    public List<OptimizationRunReport> runNightlyCommunityOptimization() {
        List<String> userIds = houseStatusQueryPort.listActiveUserIdsForOptimization();
        System.out.println("[MCP Agent] Running nightly optimization for " + userIds.size() + " active users.");
        return userIds.stream().map(this::optimizeEnergyForUser).toList();
    }

    private BatteryProposal extractProposal(McpToolResult result) {
        if (result.structuredPayload() instanceof ProposalSubmissionResult submission) {
            return submission.proposal();
        }
        if (result.contentJson() != null && !result.contentJson().isBlank()) {
            try {
                return McpJsonMapper.fromJson(result.contentJson(), ProposalSubmissionResult.class).proposal();
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}

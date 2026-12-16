package EnergyCommunity.core.mcpServer;

import EnergyCommunity.core.mcpServer.agent.AgentSchedulerContract;
import EnergyCommunity.core.mcpServer.agent.EnergyOptimizationAgentContract;
import EnergyCommunity.core.mcpServer.agent.LlmClientContract;
import EnergyCommunity.core.mcpServer.agent.impl.DefaultAgentScheduler;
import EnergyCommunity.core.mcpServer.agent.impl.EnergyOptimizationAgent;
import EnergyCommunity.core.mcpServer.agent.impl.GeminiLlmClient;
import EnergyCommunity.core.mcpServer.agent.impl.HeuristicFallbackLlmClient;
import EnergyCommunity.core.mcpServer.agent.impl.ResilientLlmClient;
import EnergyCommunity.core.mcpServer.port.ForecastQueryPort;
import EnergyCommunity.core.mcpServer.port.HouseStatusQueryPort;
import EnergyCommunity.core.mcpServer.port.ProposalStoreContract;
import EnergyCommunity.core.mcpServer.port.ProposalSubmissionPort;
import EnergyCommunity.core.mcpServer.port.impl.DemoDataPorts;
import EnergyCommunity.core.mcpServer.port.impl.HttpForecastQueryAdapter;
import EnergyCommunity.core.mcpServer.port.impl.HttpHouseStatusQueryAdapter;
import EnergyCommunity.core.mcpServer.port.impl.HttpProposalSubmissionAdapter;
import EnergyCommunity.core.mcpServer.port.impl.InMemoryProposalStore;
import EnergyCommunity.core.mcpServer.protocol.McpToolRegistry;
import EnergyCommunity.core.mcpServer.protocol.impl.DefaultMcpToolRegistry;
import EnergyCommunity.core.mcpServer.protocol.impl.RemoteHttpMcpServer;
import EnergyCommunity.core.mcpServer.tools.impl.GetForecastsTool;
import EnergyCommunity.core.mcpServer.tools.impl.GetHouseStatusTool;
import EnergyCommunity.core.mcpServer.tools.impl.ProposeBatteryScheduleTool;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Pure-Java factory assembling the complete Member 3 Remote MCP Server &amp; Agentic AI runtime.
 * Supports both standalone remote HTTP deployment ({@link #createFromConfig(McpServerConfig)})
 * and custom port wiring ({@link #createWithCustomPorts(String, int, HouseStatusQueryPort, ForecastQueryPort, ProposalSubmissionPort, LlmClientContract)}).
 */
public final class McpServerFactory {

    private McpServerFactory() {
    }

    public record McpRuntime(
            RemoteHttpMcpServer server,
            McpToolRegistry toolRegistry,
            EnergyOptimizationAgentContract agent,
            AgentSchedulerContract scheduler,
            ProposalStoreContract proposalStore,
            String llmProviderName
    ) {
        public void startAll(LocalTime nightlyTriggerTime) {
            server.start();
            scheduler.scheduleNightlyJob(nightlyTriggerTime);
        }

        public void stopAll() {
            scheduler.stopScheduler();
            server.stop();
        }
    }

    public static McpRuntime createFromConfig(McpServerConfig config) {
        Objects.requireNonNull(config, "config must not be null");

        HouseStatusQueryPort housePort;
        ForecastQueryPort forecastPort;
        if (config.demoMode()) {
            DemoDataPorts demo = new DemoDataPorts();
            housePort = demo;
            forecastPort = demo;
        } else {
            housePort = new HttpHouseStatusQueryAdapter(config.telemetryBaseUrl(), config.coreBaseUrl());
            forecastPort = new HttpForecastQueryAdapter(config.telemetryBaseUrl());
        }

        ProposalStoreContract localStore = new InMemoryProposalStore();
        ProposalSubmissionPort submissionPort = new HttpProposalSubmissionAdapter(config.coreProposalsUrl(), localStore);

        HeuristicFallbackLlmClient fallback = new HeuristicFallbackLlmClient();
        LlmClientContract llmClient;
        String llmLabel;
        if (config.geminiApiKey() != null && !config.geminiApiKey().isBlank()) {
            llmClient = new ResilientLlmClient(new GeminiLlmClient(config.geminiApiKey(), config.geminiModel()), fallback);
            llmLabel = "Google Gemini (" + config.geminiModel() + ") + Fallback";
        } else {
            llmClient = fallback;
            llmLabel = "HeuristicFallbackLlmClient (set GEMINI_API_KEY for external LLM)";
        }

        return assemble(config.host(), config.port(), housePort, forecastPort, submissionPort, localStore, llmClient, llmLabel);
    }

    public static McpRuntime createWithCustomPorts(String host,
                                                   int port,
                                                   HouseStatusQueryPort housePort,
                                                   ForecastQueryPort forecastPort,
                                                   ProposalSubmissionPort proposalPort,
                                                   LlmClientContract llmClient) {
        ProposalStoreContract store = (proposalPort instanceof ProposalStoreContract existing)
                ? existing : new InMemoryProposalStore();
        LlmClientContract resolvedLlm = llmClient != null ? llmClient : new HeuristicFallbackLlmClient();
        return assemble(host, port, housePort, forecastPort, proposalPort, store, resolvedLlm,
                resolvedLlm.getClass().getSimpleName());
    }

    private static McpRuntime assemble(String host, int port,
                                       HouseStatusQueryPort housePort,
                                       ForecastQueryPort forecastPort,
                                       ProposalSubmissionPort proposalPort,
                                       ProposalStoreContract proposalStore,
                                       LlmClientContract llmClient,
                                       String llmProviderName) {
        McpToolRegistry registry = new DefaultMcpToolRegistry();
        registry.registerTool(new GetHouseStatusTool(housePort));
        registry.registerTool(new GetForecastsTool(forecastPort));
        registry.registerTool(new ProposeBatteryScheduleTool(proposalPort));

        RemoteHttpMcpServer server = new RemoteHttpMcpServer(host, port, registry);
        EnergyOptimizationAgentContract agent = new EnergyOptimizationAgent(server, llmClient, housePort);
        AgentSchedulerContract scheduler = new DefaultAgentScheduler(agent);
        server.attachOperationalComponents(agent, scheduler, proposalStore);

        return new McpRuntime(server, registry, agent, scheduler, proposalStore, llmProviderName);
    }
}

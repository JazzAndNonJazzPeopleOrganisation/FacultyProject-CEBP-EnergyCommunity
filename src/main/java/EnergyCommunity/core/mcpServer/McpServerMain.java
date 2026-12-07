package EnergyCommunity.core.mcpServer;

import EnergyCommunity.core.mcpServer.protocol.McpTool;

import java.util.concurrent.CountDownLatch;

/**
 * Standalone entry point for running Member 3's Remote MCP Server and Nightly Optimization Agent
 * as an independent distributed service (locally or inside Docker via {@code Dockerfile.mcp}).
 */
public final class McpServerMain {

    private McpServerMain() {
    }

    public static void main(String[] args) throws InterruptedException {
        McpServerConfig config = McpServerConfig.fromEnvironment();
        McpServerFactory.McpRuntime runtime = McpServerFactory.createFromConfig(config);
        runtime.startAll(config.nightlyTriggerTime());

        int port = runtime.server().getBoundPort();
        System.out.println("==================================================================");
        System.out.println(" Energy Community - Remote MCP Server & Agentic AI (Member 3)");
        System.out.println("==================================================================");
        System.out.println(" MCP JSON-RPC Endpoint : " + runtime.server().getServerInfo().endpointUrl());
        System.out.println(" MCP SSE Endpoint      : http://localhost:" + port + "/sse");
        System.out.println(" Health Endpoint       : http://localhost:" + port + "/health");
        System.out.println(" Agent Demo Trigger    : POST http://localhost:" + port + "/api/mcp/agent/run");
        System.out.println(" Proposals Endpoint    : GET  http://localhost:" + port + "/api/mcp/proposals");
        System.out.println(" Data Mode             : " + (config.demoMode() ? "Standalone Demo Data" : "Remote HTTP (" + config.telemetryBaseUrl() + ")"));
        System.out.println(" LLM Provider          : " + runtime.llmProviderName());
        System.out.println(" Nightly Trigger Time  : " + config.nightlyTriggerTime());
        System.out.println(" Registered MCP Tools  : " + runtime.toolRegistry().getAllTools().stream().map(McpTool::getName).toList());
        System.out.println("==================================================================");

        CountDownLatch shutdownLatch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("[MCP] Shutdown signal received. Stopping MCP server and scheduler...");
            runtime.stopAll();
            shutdownLatch.countDown();
        }, "mcp-shutdown-hook"));

        shutdownLatch.await();
    }
}

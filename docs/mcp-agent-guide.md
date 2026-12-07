# MCP Server & Agentic AI Guide (Member 3)

## Overview

The `EnergyCommunity.core.mcpServer` package implements the **Remote Model Context Protocol (MCP) Server** and the **Autonomous Scheduled Energy Optimization Agent** for the Energy Community platform.

---

## Package Structure

```text
src/main/java/EnergyCommunity/core/mcpServer/
├── McpServerConfig.java                  # Environment-driven configuration
├── McpServerFactory.java                 # Pure-Java runtime factory (remote HTTP or custom ports)
├── McpServerMain.java                    # Standalone service entry point (default port 8090)
├── util/McpJsonMapper.java               # Shared Jackson ObjectMapper (ISO-8601 Instant support)
├── protocol/
│   ├── McpServerContract.java / McpTool.java / McpToolRegistry.java / ...
│   └── impl/
│       ├── DefaultMcpToolRegistry.java   # Thread-safe ordered tool registry
│       ├── RemoteHttpMcpServer.java      # Remote JSON-RPC 2.0 MCP Server (HTTP + SSE)
│       └── RemoteMcpClient.java          # Remote HTTP JSON-RPC 2.0 MCP Client
├── tools/
│   ├── GetHouseStatusToolContract.java / GetForecastsToolContract.java / ProposeBatteryScheduleToolContract.java
│   ├── model/                            # Domain models (HouseStatusReadResult, ForecastReadResult, BatteryProposal, ...)
│   └── impl/
│       ├── GetHouseStatusTool.java       # MCP Tool 1 (Read): get_house_status(user_id)
│       ├── GetForecastsTool.java         # MCP Tool 2 (Read): get_forecasts(latitude, longitude, region_name)
│       └── ProposeBatteryScheduleTool.java # MCP Tool 3 (Propose Change): propose_battery_schedule(user_id, action_plan)
├── port/
│   ├── HouseStatusQueryPort.java / ForecastQueryPort.java / ProposalSubmissionPort.java / ProposalStoreContract.java
│   └── impl/
│       ├── HttpHouseStatusQueryAdapter.java    # REST client -> Telemetry & Core APIs
│       ├── HttpForecastQueryAdapter.java       # REST client -> Telemetry Forecast API
│       ├── HttpProposalSubmissionAdapter.java  # REST client -> Core Proposals API (+ local fallback)
│       ├── InMemoryProposalStore.java          # Thread-safe PENDING/ACCEPTED/REJECTED proposal store
│       └── DemoDataPorts.java                  # Standalone realistic Timisoara simulation dataset
└── agent/
    ├── AgentSchedulerContract.java / EnergyOptimizationAgentContract.java / LlmClientContract.java
    └── impl/
        ├── EnergyOptimizationAgent.java        # Multi-step MCP tool-calling orchestrator
        ├── DefaultAgentScheduler.java          # Daily evening scheduler + immediate trigger
        ├── GeminiLlmClient.java                # Google Gemini Free Tier native function-calling client
        ├── HeuristicFallbackLlmClient.java     # Deterministic multi-step MCP reasoning fallback
        └── ResilientLlmClient.java             # External LLM decorator with automatic fallback
```

---

## Exposed MCP Tools (JSON-RPC 2.0)

| Tool Name | Category | Arguments | Output | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `get_house_status` | **Read** | `user_id` (`string`) | `HouseStatusReadResult` | Retrieves battery level (%), capacity (kWh), load (kW), solar output (kW), coordinates, and EV proximity status. |
| `get_forecasts` | **Read** | `latitude`, `longitude`, `region_name` (opt.) | `ForecastReadResult` | Retrieves 24-hour solar irradiance (W/m^2) and dynamic grid tariffs (EUR/kWh). |
| `propose_battery_schedule` | **Propose Change** | `user_id`, `action_plan` (`object`) | `ProposalSubmissionResult` | Creates a `PENDING` battery optimization proposal for user review in the mobile app. |

---

## Running Locally & in Docker

### 1. Run Automated Tests
```bash
mvn test
```

### 2. Run Locally (Standalone Demo or Remote Backend Integration)
```bash
mvn compile dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lib

# Standalone demo mode (uses DemoDataPorts + deterministic fallback)
java -cp "target/classes:target/lib/*" EnergyCommunity.core.mcpServer.McpServerMain

# With Google Gemini Free Tier + Remote Telemetry & Core Services
GEMINI_API_KEY="your-gemini-key" \
TELEMETRY_BASE_URL="http://localhost:8081" \
CORE_BASE_URL="http://localhost:8080" \
MCP_DEMO_MODE=false \
java -cp "target/classes:target/lib/*" EnergyCommunity.core.mcpServer.McpServerMain
```

### 3. Run in Docker (`Dockerfile.mcp`)
```bash
docker build -f Dockerfile.mcp -t energy-mcp-server:latest .
docker run --rm -p 8090:8090 \
  -e MCP_SERVER_PORT=8090 \
  -e AGENT_NIGHTLY_TIME=20:00 \
  -e GEMINI_API_KEY="your-optional-gemini-key" \
  energy-mcp-server:latest
```

---

## Live Demo `curl` Commands

```bash
# Health check
curl -s http://localhost:8090/health

# MCP JSON-RPC 2.0: list tools
curl -s -X POST http://localhost:8090/mcp -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}'

# MCP JSON-RPC 2.0: call get_house_status
curl -s -X POST http://localhost:8090/mcp -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"get_house_status","arguments":{"user_id":"1"}}}'

# Trigger autonomous optimization agent on demand
curl -s -X POST http://localhost:8090/api/mcp/agent/run

# Inspect and approve generated proposals
curl -s http://localhost:8090/api/mcp/proposals
curl -s -X POST http://localhost:8090/api/mcp/proposals/<proposal-id>/accept
```

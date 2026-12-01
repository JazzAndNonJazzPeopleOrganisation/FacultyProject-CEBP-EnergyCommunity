package EnergyCommunity.core.mcpServer.agent.impl;

import EnergyCommunity.core.mcpServer.agent.LlmClientContract;
import EnergyCommunity.core.mcpServer.agent.model.LlmMessage;
import EnergyCommunity.core.mcpServer.agent.model.LlmResponse;
import EnergyCommunity.core.mcpServer.agent.model.LlmToolCall;
import EnergyCommunity.core.mcpServer.protocol.McpTool;
import EnergyCommunity.core.mcpServer.tools.GetForecastsToolContract;
import EnergyCommunity.core.mcpServer.tools.GetHouseStatusToolContract;
import EnergyCommunity.core.mcpServer.tools.ProposeBatteryScheduleToolContract;
import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.mcpServer.tools.model.ForecastPointData;
import EnergyCommunity.core.mcpServer.tools.model.ForecastReadResult;
import EnergyCommunity.core.mcpServer.tools.model.HouseStatusReadResult;
import EnergyCommunity.core.mcpServer.tools.model.ProposalSubmissionResult;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic multi-step reasoning engine implementing {@link LlmClientContract}.
 * Executes the full MCP tool-calling state machine ({@code get_house_status} -> {@code get_forecasts}
 * -> {@code propose_battery_schedule} -> summary) without requiring an external API key.
 */
public class HeuristicFallbackLlmClient implements LlmClientContract {

    private static final Pattern USER_ID_PATTERN = Pattern.compile("user_id=([^\\s,.;)]+)");
    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    @Override
    public LlmResponse generateWithTools(List<LlmMessage> messages, List<McpTool> availableTools) {
        String userId = extractTargetUserId(messages);
        String houseJson = findToolOutput(messages, GetHouseStatusToolContract.TOOL_NAME);
        String forecastJson = findToolOutput(messages, GetForecastsToolContract.TOOL_NAME);
        String proposalJson = findToolOutput(messages, ProposeBatteryScheduleToolContract.TOOL_NAME);

        if (houseJson == null) {
            return new LlmResponse("Inspecting household telemetry.",
                    List.of(new LlmToolCall("call-status", GetHouseStatusToolContract.TOOL_NAME, Map.of("user_id", userId))));
        }

        HouseStatusReadResult status;
        try {
            status = McpJsonMapper.fromJson(houseJson, HouseStatusReadResult.class);
        } catch (Exception e) {
            return new LlmResponse("Could not retrieve house status: " + houseJson, List.of());
        }

        if (forecastJson == null) {
            double lat = status.location() != null ? status.location().latitude() : 45.7489;
            double lon = status.location() != null ? status.location().longitude() : 21.2087;
            String region = status.location() != null && status.location().regionName() != null
                    ? status.location().regionName() : "Timisoara";
            return new LlmResponse("Fetching 24h solar & tariff forecast.",
                    List.of(new LlmToolCall("call-forecast", GetForecastsToolContract.TOOL_NAME,
                            Map.of("latitude", lat, "longitude", lon, "region_name", region))));
        }

        ForecastReadResult forecast;
        try {
            forecast = McpJsonMapper.fromJson(forecastJson, ForecastReadResult.class);
        } catch (Exception e) {
            return new LlmResponse("Could not retrieve forecast: " + forecastJson, List.of());
        }

        if (proposalJson == null) {
            return new LlmResponse("Submitting optimal next-day battery schedule.",
                    List.of(new LlmToolCall("call-propose", ProposeBatteryScheduleToolContract.TOOL_NAME,
                            Map.of("user_id", status.userId(), "action_plan", buildActionPlan(status, forecast)))));
        }

        try {
            ProposalSubmissionResult res = McpJsonMapper.fromJson(proposalJson, ProposalSubmissionResult.class);
            if (res.acceptedBySystem() && res.proposal() != null) {
                return new LlmResponse(String.format(Locale.ROOT,
                        "Completed optimization for user %s: created PENDING proposal %s (%s, est. gain %.2f EUR).",
                        status.userId(), res.proposal().id(), res.proposal().description(),
                        res.proposal().estimatedProfit() != null ? res.proposal().estimatedProfit() : 0.0), List.of());
            }
        } catch (Exception ignored) {
        }
        return new LlmResponse("Optimization completed: " + proposalJson, List.of());
    }

    private Map<String, Object> buildActionPlan(HouseStatusReadResult status, ForecastReadResult forecast) {
        List<ForecastPointData> points = forecast.points() != null ? forecast.points() : List.of();
        ForecastPointData peakPrice = points.stream().max(Comparator.comparingDouble(ForecastPointData::pricePerKwh))
                .orElse(new ForecastPointData(Instant.now().plusSeconds(43200), 0.0, 0.42));
        ForecastPointData lowPrice = points.stream().min(Comparator.comparingDouble(ForecastPointData::pricePerKwh))
                .orElse(new ForecastPointData(Instant.now().plusSeconds(14400), 0.0, 0.12));
        ForecastPointData peakSolar = points.stream().max(Comparator.comparingDouble(ForecastPointData::solarRadiationWm2))
                .orElse(new ForecastPointData(Instant.now().plusSeconds(28800), 700.0, 0.17));

        BatteryActionType type;
        int pct;
        Instant executeAt;
        double profit;
        String desc;
        String reason;

        if (status.evApproachingHome()) {
            type = BatteryActionType.HOLD_FOR_EV;
            pct = Math.max(20, Math.min(status.batteryLevelPercent(), 80));
            executeAt = Instant.now().plusSeconds(1800);
            profit = round2(status.batteryCapacityKwh() * (pct / 100.0) * Math.max(0.0, peakPrice.pricePerKwh() - lowPrice.pricePerKwh()));
            desc = String.format(Locale.ROOT, "Reserve %d%% battery for approaching EV charging", pct);
            reason = String.format(Locale.ROOT, "EV detected approaching home (battery %d%%); pausing exports to avoid %.2f EUR/kWh peak charging.",
                    status.batteryLevelPercent(), peakPrice.pricePerKwh());
        } else if (status.batteryLevelPercent() >= 60 && peakPrice.pricePerKwh() >= 0.30) {
            type = BatteryActionType.SELL_TO_GRID;
            pct = Math.max(15, Math.min(45, status.batteryLevelPercent() - 30));
            executeAt = peakPrice.time();
            profit = round2(status.batteryCapacityKwh() * (pct / 100.0) * peakPrice.pricePerKwh());
            desc = String.format(Locale.ROOT, "Sell %d%% of battery at %s (%.2f EUR/kWh)", pct, HOUR_FMT.format(executeAt), peakPrice.pricePerKwh());
            reason = String.format(Locale.ROOT, "High charge (%d%%) and %.0f W/m^2 midday solar allow selling at peak tariff for ~%.2f EUR.",
                    status.batteryLevelPercent(), peakSolar.solarRadiationWm2(), profit);
        } else if (status.batteryLevelPercent() < 35 && lowPrice.pricePerKwh() <= 0.18) {
            type = BatteryActionType.CHARGE_FROM_GRID;
            pct = Math.min(80, 85 - status.batteryLevelPercent());
            executeAt = lowPrice.time();
            profit = round2(status.batteryCapacityKwh() * (pct / 100.0) * Math.max(0.0, peakPrice.pricePerKwh() - lowPrice.pricePerKwh()));
            desc = String.format(Locale.ROOT, "Charge %d%% battery at off-peak %s (%.2f EUR/kWh)", pct, HOUR_FMT.format(executeAt), lowPrice.pricePerKwh());
            reason = String.format(Locale.ROOT, "Low battery (%d%%); off-peak pre-charging saves ~%.2f EUR vs evening peak.",
                    status.batteryLevelPercent(), profit);
        } else {
            type = BatteryActionType.CHARGE_FROM_SOLAR;
            pct = Math.max(20, Math.min(50, 90 - status.batteryLevelPercent()));
            executeAt = peakSolar.time();
            profit = round2(status.batteryCapacityKwh() * (pct / 100.0) * peakPrice.pricePerKwh());
            desc = String.format(Locale.ROOT, "Store %d%% solar surplus at %s", pct, HOUR_FMT.format(executeAt));
            reason = String.format(Locale.ROOT, "Storing midday solar peak (%.0f W/m^2) to offset %.2f EUR/kWh evening rates.",
                    peakSolar.solarRadiationWm2(), peakPrice.pricePerKwh());
        }

        Map<String, Object> plan = new LinkedHashMap<>();
        plan.put("house_id", status.houseId());
        plan.put("action_type", type.name());
        plan.put("battery_percentage", pct);
        plan.put("execute_at", executeAt.toString());
        plan.put("estimated_profit_eur", profit);
        plan.put("description", desc);
        plan.put("reasoning", reason);
        return plan;
    }

    private String extractTargetUserId(List<LlmMessage> messages) {
        for (LlmMessage msg : messages) {
            if ("user".equals(msg.role()) && msg.content() != null) {
                Matcher m = USER_ID_PATTERN.matcher(msg.content());
                if (m.find()) return m.group(1);
            }
        }
        return "1";
    }

    private String findToolOutput(List<LlmMessage> messages, String toolName) {
        String prefix = toolName + "::";
        for (int i = messages.size() - 1; i >= 0; i--) {
            LlmMessage m = messages.get(i);
            if ("tool".equals(m.role()) && m.toolCallId() != null && m.toolCallId().startsWith(prefix)) {
                return m.content();
            }
        }
        return null;
    }

    private double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}

package EnergyCommunity.core.telemetry.client.impl;

import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.util.TelemetryJsonCodec;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stateless mapper converting Core Energy Service {@code House} JSON payloads
 * into read-only {@link HouseHardwareConfig} and {@link HouseSimulationProfile} records.
 */
public final class CoreHouseMapper {

    public static final double DEFAULT_LATITUDE = 45.7489;
    public static final double DEFAULT_LONGITUDE = 21.2087;
    private static final double DEFAULT_BASELINE_LOAD_KW = 1.4;
    private static final double DEFAULT_PANEL_EFFICIENCY_PERCENT = 20.0;
    private static final double DEFAULT_INITIAL_SOC_PERCENT = 65.0;

    public Optional<HouseSimulationProfile> parseSingleHouse(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        JsonNode root = TelemetryJsonCodec.readTree(json);
        return mapHouseNode(root);
    }

    public List<HouseSimulationProfile> parseHouseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        JsonNode root = TelemetryJsonCodec.readTree(json);
        if (!root.isArray()) {
            return mapHouseNode(root).map(List::of).orElse(List.of());
        }
        List<HouseSimulationProfile> profiles = new ArrayList<>();
        for (JsonNode item : root) {
            mapHouseNode(item).ifPresent(profiles::add);
        }
        return List.copyOf(profiles);
    }

    private Optional<HouseSimulationProfile> mapHouseNode(JsonNode node) {
        if (node == null || !node.isObject() || !node.hasNonNull("id")) {
            return Optional.empty();
        }
        long houseId = node.get("id").asLong();
        Long userId = extractUserId(node, houseId);
        String name = extractTextOrDefault(node, "name", "House-" + houseId);
        double latitude = extractDoubleOrDefault(node, "latitude", DEFAULT_LATITUDE);
        double longitude = extractDoubleOrDefault(node, "longitude", DEFAULT_LONGITUDE);
        double baselineLoadKw = positiveOrDefault(node.path("currentConsumptionKw").asDouble(0.0), DEFAULT_BASELINE_LOAD_KW);

        BatterySummary battery = summarizeBatteries(node.path("batteries"), houseId);
        SolarSummary solar = summarizeSolarPanels(node.path("solarPanels"));

        HouseHardwareConfig hardware = new HouseHardwareConfig(
                houseId,
                userId,
                name,
                latitude,
                longitude,
                battery.totalCapacityKwh(),
                battery.maxPowerKw(),
                solar.totalCapacityKw(),
                solar.panelCount(),
                baselineLoadKw
        );
        return Optional.of(new HouseSimulationProfile(
                hardware,
                battery.primaryBatteryId(),
                battery.averageChargePercent(),
                solar.effectiveCapacityKw()
        ));
    }

    private static Long extractUserId(JsonNode houseNode, long fallbackHouseId) {
        JsonNode userNode = houseNode.path("user");
        if (userNode.hasNonNull("id")) {
            return userNode.get("id").asLong();
        }
        if (houseNode.hasNonNull("userId")) {
            return houseNode.get("userId").asLong();
        }
        return fallbackHouseId;
    }

    private static BatterySummary summarizeBatteries(JsonNode batteriesNode, long houseId) {
        if (!batteriesNode.isArray() || batteriesNode.isEmpty()) {
            return new BatterySummary(houseId, 0.0, 0.0, DEFAULT_INITIAL_SOC_PERCENT);
        }
        long primaryId = houseId;
        double totalCapacity = 0.0;
        double totalPower = 0.0;
        double weightedCharge = 0.0;
        boolean primaryCaptured = false;

        for (JsonNode battery : batteriesNode) {
            if (!primaryCaptured && battery.hasNonNull("id")) {
                primaryId = battery.get("id").asLong();
                primaryCaptured = true;
            }
            double capacity = Math.max(0.0, battery.path("capacityKwh").asDouble(0.0));
            double maxPower = Math.max(0.0, battery.path("maxPowerKw").asDouble(5.0));
            double chargePct = clampPercent(battery.path("currentChargePercentage").asDouble(DEFAULT_INITIAL_SOC_PERCENT));
            totalCapacity += capacity;
            totalPower += maxPower;
            weightedCharge += (capacity > 0.0 ? capacity : 1.0) * chargePct;
        }
        double divisor = (totalCapacity > 0.0) ? totalCapacity : batteriesNode.size();
        double averageCharge = clampPercent(weightedCharge / divisor);
        return new BatterySummary(primaryId, totalCapacity, totalPower, averageCharge);
    }

    private static SolarSummary summarizeSolarPanels(JsonNode panelsNode) {
        if (!panelsNode.isArray() || panelsNode.isEmpty()) {
            return new SolarSummary(0.0, 0.0, 0);
        }
        double totalCapacity = 0.0;
        double effectiveCapacity = 0.0;
        int count = 0;

        for (JsonNode panel : panelsNode) {
            double capacity = Math.max(0.0, panel.path("maxCapacityKw").asDouble(0.0));
            double efficiency = panel.path("efficiency").asDouble(DEFAULT_PANEL_EFFICIENCY_PERCENT);
            String orientation = panel.path("orientation").asText("SOUTH");

            double efficiencyFactor = clamp(efficiency / DEFAULT_PANEL_EFFICIENCY_PERCENT, 0.5, 1.5);
            double orientationFactor = orientationFactor(orientation);

            totalCapacity += capacity;
            effectiveCapacity += capacity * efficiencyFactor * orientationFactor;
            count++;
        }
        return new SolarSummary(totalCapacity, effectiveCapacity, count);
    }

    private static double orientationFactor(String orientation) {
        if (orientation == null) {
            return 1.0;
        }
        return switch (orientation.trim().toUpperCase()) {
            case "SOUTH" -> 1.0;
            case "SOUTH_EAST", "SOUTH_WEST" -> 0.92;
            case "EAST", "WEST" -> 0.80;
            case "NORTH_EAST", "NORTH_WEST" -> 0.65;
            case "NORTH" -> 0.55;
            default -> 1.0;
        };
    }

    private static String extractTextOrDefault(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        return (value != null && !value.isNull() && !value.asText().isBlank()) ? value.asText().trim() : fallback;
    }

    private static double extractDoubleOrDefault(JsonNode node, String field, double fallback) {
        JsonNode value = node.get(field);
        return (value != null && value.isNumber()) ? value.asDouble() : fallback;
    }

    private static double positiveOrDefault(double value, double fallback) {
        return value > 0.0 ? value : fallback;
    }

    private static double clampPercent(double value) {
        return clamp(value, 0.0, 100.0);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private record BatterySummary(long primaryBatteryId, double totalCapacityKwh, double maxPowerKw, double averageChargePercent) {
    }

    private record SolarSummary(double totalCapacityKw, double effectiveCapacityKw, int panelCount) {
    }
}

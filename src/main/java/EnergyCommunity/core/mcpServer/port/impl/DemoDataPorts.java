package EnergyCommunity.core.mcpServer.port.impl;

import EnergyCommunity.core.mcpServer.port.ForecastQueryPort;
import EnergyCommunity.core.mcpServer.port.HouseStatusQueryPort;
import EnergyCommunity.core.mcpServer.tools.model.ForecastPointData;
import EnergyCommunity.core.mcpServer.tools.model.ForecastReadResult;
import EnergyCommunity.core.mcpServer.tools.model.GeoLocationInput;
import EnergyCommunity.core.mcpServer.tools.model.HouseStatusReadResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Self-contained realistic Timisoara Energy Community simulation dataset implementing
 * {@link HouseStatusQueryPort} and {@link ForecastQueryPort} for standalone demo mode.
 */
public class DemoDataPorts implements HouseStatusQueryPort, ForecastQueryPort {

    private final Map<String, HouseStatusReadResult> demoHouses = new LinkedHashMap<>();

    public DemoDataPorts() {
        Instant now = Instant.now();
        // High battery (82%), no EV approaching -> optimal for SELL_TO_GRID at evening tariff peak
        demoHouses.put("1", new HouseStatusReadResult("1", "101",
                new GeoLocationInput(45.7489, 21.2087, "Timisoara-Central"), 82, 15.0, 1.4, 3.8, false, now));
        // Medium-high battery (68%), EV approaching home -> triggers HOLD_FOR_EV safety reservation
        demoHouses.put("2", new HouseStatusReadResult("2", "102",
                new GeoLocationInput(45.7606, 21.2267, "Timisoara-North"), 68, 13.5, 2.1, 2.5, true, now));
        // Low battery (22%), no EV approaching -> optimal for CHARGE_FROM_GRID at off-peak tariff
        demoHouses.put("3", new HouseStatusReadResult("3", "103",
                new GeoLocationInput(45.7350, 21.1950, "Timisoara-South"), 22, 12.0, 1.9, 0.4, false, now));
    }

    @Override
    public Optional<HouseStatusReadResult> fetchHouseStatusByUserId(String userId) {
        return userId == null ? Optional.empty() : Optional.ofNullable(demoHouses.get(userId.trim()));
    }

    @Override
    public List<String> listActiveUserIdsForOptimization() {
        return List.copyOf(demoHouses.keySet());
    }

    @Override
    public ForecastReadResult fetchForecastForLocation(GeoLocationInput location) {
        double lat = location != null ? location.latitude() : 45.7489;
        double lon = location != null ? location.longitude() : 21.2087;
        String region = (location != null && location.regionName() != null && !location.regionName().isBlank())
                ? location.regionName() : "Timisoara";

        LocalDate tomorrow = LocalDate.now(ZoneOffset.UTC).plusDays(1);
        List<ForecastPointData> points = new ArrayList<>(24);

        for (int hour = 0; hour < 24; hour++) {
            Instant slot = LocalDateTime.of(tomorrow.getYear(), tomorrow.getMonth(), tomorrow.getDayOfMonth(), hour, 0)
                    .toInstant(ZoneOffset.UTC);
            double solarWm2 = (hour >= 6 && hour <= 20)
                    ? Math.round(780.0 * Math.sin(Math.PI * (hour - 6) / 14.0) * 10.0) / 10.0 : 0.0;
            double priceEur = switch (hour) {
                case 3 -> 0.10;
                case 2, 4 -> 0.12;
                case 11, 12, 13, 14, 15 -> 0.16;
                case 19 -> 0.46;
                case 18, 20 -> 0.41;
                case 17, 21 -> 0.34;
                default -> 0.22;
            };
            points.add(new ForecastPointData(slot, solarWm2, priceEur));
        }

        return new ForecastReadResult(new GeoLocationInput(lat, lon, region), Instant.now(), 24, List.copyOf(points));
    }
}

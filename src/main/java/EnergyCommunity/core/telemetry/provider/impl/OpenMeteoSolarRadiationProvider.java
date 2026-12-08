package EnergyCommunity.core.telemetry.provider.impl;

import EnergyCommunity.core.telemetry.client.impl.HttpTextTransport;
import EnergyCommunity.core.telemetry.model.ForecastPoint;
import EnergyCommunity.core.telemetry.provider.SolarRadiationProvider;
import EnergyCommunity.core.telemetry.util.TelemetryJsonCodec;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * {@link SolarRadiationProvider} querying the keyless Open-Meteo hourly solar irradiance API.
 */
public class OpenMeteoSolarRadiationProvider implements SolarRadiationProvider {

    private static final double DEFAULT_LAT = 45.7489;
    private static final double DEFAULT_LON = 21.2087;

    private final HttpTextTransport transport;
    private final String baseUrl;

    public OpenMeteoSolarRadiationProvider(HttpTextTransport transport, String baseUrl) {
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.baseUrl = (baseUrl == null || baseUrl.isBlank())
                ? "https://api.open-meteo.com/v1/forecast"
                : baseUrl.trim();
    }

    @Override
    public List<ForecastPoint> getSolarRadiationForecast(
            Double latitude, Double longitude, Instant fromTime, int horizonHours) {
        double lat = (latitude != null) ? latitude : DEFAULT_LAT;
        double lon = (longitude != null) ? longitude : DEFAULT_LON;
        int hours = Math.max(1, horizonHours);
        Instant start = (fromTime != null ? fromTime : Instant.now()).truncatedTo(ChronoUnit.HOURS);

        String url = buildForecastUrl(lat, lon);
        String body = transport.get(url)
                .orElseThrow(() -> new IllegalStateException("Open-Meteo returned no data for " + url));

        Map<Instant, Double> hourlyIrradiance = parseHourlyRadiation(body);
        if (hourlyIrradiance.isEmpty()) {
            throw new IllegalStateException("Open-Meteo response contained no hourly solar points");
        }

        List<ForecastPoint> points = new ArrayList<>(hours);
        for (int i = 0; i < hours; i++) {
            Instant slot = start.plus(i, ChronoUnit.HOURS);
            Double wm2 = hourlyIrradiance.get(slot);
            if (wm2 == null) {
                throw new IllegalStateException("Missing Open-Meteo solar irradiance point for " + slot);
            }
            points.add(new ForecastPoint(slot, Math.max(0.0, wm2), 0.0));
        }
        return List.copyOf(points);
    }

    @Override
    public double getInstantaneousRadiation(Double latitude, Double longitude, Instant atTime) {
        Instant target = (atTime != null ? atTime : Instant.now()).truncatedTo(ChronoUnit.HOURS);
        return getSolarRadiationForecast(latitude, longitude, target, 1).getFirst().solarRadiationWm2();
    }

    private String buildForecastUrl(double lat, double lon) {
        return String.format(
                Locale.ROOT,
                "%s?latitude=%.4f&longitude=%.4f&hourly=shortwave_radiation&timezone=GMT&forecast_days=2",
                baseUrl,
                lat,
                lon
        );
    }

    private static Map<Instant, Double> parseHourlyRadiation(String json) {
        JsonNode root = TelemetryJsonCodec.readTree(json);
        JsonNode hourly = root.path("hourly");
        JsonNode times = hourly.path("time");
        JsonNode values = hourly.path("shortwave_radiation");
        if (!times.isArray() || !values.isArray()) {
            return Map.of();
        }
        int len = Math.min(times.size(), values.size());
        Map<Instant, Double> result = new LinkedHashMap<>(len);
        for (int i = 0; i < len; i++) {
            String rawTime = times.get(i).asText("");
            JsonNode valNode = values.get(i);
            if (!rawTime.isBlank() && valNode != null && valNode.isNumber()) {
                Instant timestamp = parseOpenMeteoTime(rawTime);
                result.put(timestamp, valNode.asDouble());
            }
        }
        return result;
    }

    private static Instant parseOpenMeteoTime(String raw) {
        if (raw.endsWith("Z") || raw.contains("+")) {
            return Instant.parse(raw);
        }
        return LocalDateTime.parse(raw).toInstant(ZoneOffset.UTC);
    }
}

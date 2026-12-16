package EnergyCommunity.core.mcpServer.port.impl;

import EnergyCommunity.core.mcpServer.port.ForecastQueryPort;
import EnergyCommunity.core.mcpServer.tools.model.ForecastPointData;
import EnergyCommunity.core.mcpServer.tools.model.ForecastReadResult;
import EnergyCommunity.core.mcpServer.tools.model.GeoLocationInput;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Remote HTTP adapter implementing {@link ForecastQueryPort}.
 * Calls Member 2's Telemetry REST API ({@code GET /api/v1/telemetry/forecasts?latitude=...&longitude=...}).
 */
public class HttpForecastQueryAdapter implements ForecastQueryPort {

    private final String telemetryBaseUrl;
    private final HttpClient httpClient;

    public HttpForecastQueryAdapter(String telemetryBaseUrl) {
        this(telemetryBaseUrl, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    public HttpForecastQueryAdapter(String telemetryBaseUrl, HttpClient httpClient) {
        this.telemetryBaseUrl = (telemetryBaseUrl != null && telemetryBaseUrl.endsWith("/"))
                ? telemetryBaseUrl.substring(0, telemetryBaseUrl.length() - 1) : telemetryBaseUrl;
        this.httpClient = httpClient;
    }

    @Override
    public ForecastReadResult fetchForecastForLocation(GeoLocationInput location) {
        double lat = location != null ? location.latitude() : 45.7489;
        double lon = location != null ? location.longitude() : 21.2087;
        String url = String.format(Locale.ROOT, "%s/api/v1/telemetry/forecasts?latitude=%.6f&longitude=%.6f",
                telemetryBaseUrl, lat, lon);
        try {
            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).timeout(Duration.ofSeconds(8))
                    .header("Accept", "application/json").GET().build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("Telemetry forecast request failed with HTTP " + resp.statusCode());
            }

            JsonNode root = McpJsonMapper.parseTree(resp.body());
            String region = (location != null && location.regionName() != null && !location.regionName().isBlank())
                    ? location.regionName() : root.path("regionName").asText("Timisoara");
            List<ForecastPointData> points = new ArrayList<>();
            root.path("points").forEach(p -> points.add(new ForecastPointData(
                    parseInstantOrNow(p.path("time").asText(null)),
                    p.path("solarRadiationWm2").asDouble(0.0),
                    p.path("pricePerKwh").asDouble(0.20)
            )));

            return new ForecastReadResult(
                    new GeoLocationInput(lat, lon, region),
                    parseInstantOrNow(root.path("generatedAt").asText(null)),
                    root.path("horizonHours").asInt(24),
                    List.copyOf(points)
            );
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Error fetching forecast from " + url + ": " + e.getMessage(), e);
        }
    }

    private Instant parseInstantOrNow(String raw) {
        try {
            return (raw == null || raw.isBlank()) ? Instant.now() : Instant.parse(raw);
        } catch (Exception e) {
            return Instant.now();
        }
    }
}

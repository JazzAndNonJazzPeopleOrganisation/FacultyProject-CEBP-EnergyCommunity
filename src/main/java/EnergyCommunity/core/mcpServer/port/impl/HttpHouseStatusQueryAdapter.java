package EnergyCommunity.core.mcpServer.port.impl;

import EnergyCommunity.core.mcpServer.port.HouseStatusQueryPort;
import EnergyCommunity.core.mcpServer.tools.model.GeoLocationInput;
import EnergyCommunity.core.mcpServer.tools.model.HouseStatusReadResult;
import EnergyCommunity.core.mcpServer.util.McpJsonMapper;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Remote HTTP adapter implementing {@link HouseStatusQueryPort}.
 * Queries Member 2's Telemetry REST API ({@code /api/v1/telemetry/...}) and optionally
 * enriches household coordinates from Member 1's Core REST API ({@code /api/v1/houses/user/{userId}}).
 */
public class HttpHouseStatusQueryAdapter implements HouseStatusQueryPort {

    private static final double DEFAULT_LAT = 45.7489;
    private static final double DEFAULT_LON = 21.2087;
    private static final String DEFAULT_REGION = "Timisoara";

    private final String telemetryBaseUrl;
    private final String coreBaseUrl;
    private final HttpClient httpClient;

    public HttpHouseStatusQueryAdapter(String telemetryBaseUrl, String coreBaseUrl) {
        this(telemetryBaseUrl, coreBaseUrl, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    public HttpHouseStatusQueryAdapter(String telemetryBaseUrl, String coreBaseUrl, HttpClient httpClient) {
        this.telemetryBaseUrl = stripTrailingSlash(telemetryBaseUrl);
        this.coreBaseUrl = (coreBaseUrl != null && !coreBaseUrl.isBlank()) ? stripTrailingSlash(coreBaseUrl) : null;
        this.httpClient = httpClient;
    }

    @Override
    public Optional<HouseStatusReadResult> fetchHouseStatusByUserId(String userId) {
        if (userId == null || userId.isBlank() || telemetryBaseUrl == null || telemetryBaseUrl.isBlank()) {
            return Optional.empty();
        }
        String encoded = URLEncoder.encode(userId.trim(), StandardCharsets.UTF_8);
        String url = telemetryBaseUrl + "/api/v1/telemetry/users/" + encoded + "/status";
        try {
            HttpResponse<String> resp = sendGet(url, Duration.ofSeconds(8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return Optional.empty();
            }
            JsonNode root = McpJsonMapper.parseTree(resp.body());
            String resolvedUserId = textOrDefault(root, "userId", userId.trim());
            String houseId = textOrDefault(root, "houseId", "house-" + resolvedUserId);
            GeoLocationInput location = resolveLocationFromCore(encoded).orElseGet(() -> extractLocation(root));

            return Optional.of(new HouseStatusReadResult(
                    resolvedUserId,
                    houseId,
                    location,
                    root.path("batteryLevelPercent").asInt(50),
                    root.path("batteryCapacityKwh").asDouble(13.5),
                    root.path("currentConsumptionKw").asDouble(1.2),
                    root.path("currentSolarProductionKw").asDouble(0.0),
                    root.path("evApproachingHome").asBoolean(false),
                    parseInstantOrNow(root.path("updatedAt").asText(null))
            ));
        } catch (Exception e) {
            System.err.println("[MCP] Error querying Telemetry house status at " + url + ": " + e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public List<String> listActiveUserIdsForOptimization() {
        if (telemetryBaseUrl == null || telemetryBaseUrl.isBlank()) {
            return List.of();
        }
        String url = telemetryBaseUrl + "/api/v1/telemetry/houses/status";
        try {
            HttpResponse<String> resp = sendGet(url, Duration.ofSeconds(8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return List.of();
            }
            JsonNode array = McpJsonMapper.parseTree(resp.body());
            if (!array.isArray()) {
                return List.of();
            }
            Set<String> userIds = new LinkedHashSet<>();
            array.forEach(item -> {
                if (item.hasNonNull("userId")) userIds.add(item.get("userId").asText());
            });
            return new ArrayList<>(userIds);
        } catch (Exception e) {
            System.err.println("[MCP] Error listing active users from Telemetry Service: " + e.getMessage());
            return List.of();
        }
    }

    private Optional<GeoLocationInput> resolveLocationFromCore(String encodedUserId) {
        if (coreBaseUrl == null) return Optional.empty();
        try {
            HttpResponse<String> resp = sendGet(coreBaseUrl + "/api/v1/houses/user/" + encodedUserId, Duration.ofSeconds(5));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) return Optional.empty();
            JsonNode houses = McpJsonMapper.parseTree(resp.body());
            JsonNode first = houses.isArray() && !houses.isEmpty() ? houses.get(0) : houses;
            if (first != null && first.hasNonNull("latitude") && first.hasNonNull("longitude")) {
                return Optional.of(new GeoLocationInput(
                        first.get("latitude").asDouble(),
                        first.get("longitude").asDouble(),
                        textOrDefault(first, "name", DEFAULT_REGION)));
            }
        } catch (Exception ignored) {
        }
        return Optional.empty();
    }

    private GeoLocationInput extractLocation(JsonNode root) {
        if (root.hasNonNull("latitude") && root.hasNonNull("longitude")) {
            return new GeoLocationInput(root.get("latitude").asDouble(), root.get("longitude").asDouble(),
                    textOrDefault(root, "regionName", DEFAULT_REGION));
        }
        return new GeoLocationInput(DEFAULT_LAT, DEFAULT_LON, DEFAULT_REGION);
    }

    private HttpResponse<String> sendGet(String url, Duration timeout) throws Exception {
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).timeout(timeout)
                .header("Accept", "application/json").GET().build();
        return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String textOrDefault(JsonNode node, String field, String fallback) {
        if (node != null && node.hasNonNull(field) && !node.get(field).asText().isBlank()) {
            return node.get(field).asText();
        }
        return fallback;
    }

    private Instant parseInstantOrNow(String raw) {
        try {
            return (raw == null || raw.isBlank()) ? Instant.now() : Instant.parse(raw);
        } catch (Exception e) {
            return Instant.now();
        }
    }

    private String stripTrailingSlash(String url) {
        return (url != null && url.endsWith("/")) ? url.substring(0, url.length() - 1) : url;
    }
}

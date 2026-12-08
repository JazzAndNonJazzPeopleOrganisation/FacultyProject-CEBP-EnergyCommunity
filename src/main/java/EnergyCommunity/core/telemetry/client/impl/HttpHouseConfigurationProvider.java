package EnergyCommunity.core.telemetry.client.impl;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.HouseSimulationProfileProvider;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-only HTTP client querying Core Energy Service ({@code /api/v1/houses/**})
 * without ever connecting to PostgreSQL directly.
 */
public class HttpHouseConfigurationProvider implements HouseConfigurationProvider, HouseSimulationProfileProvider {

    private static final Logger log = LoggerFactory.getLogger(HttpHouseConfigurationProvider.class);

    private final HttpTextTransport transport;
    private final CoreHouseMapper mapper;
    private final String coreBaseUrl;
    private final boolean demoFallbackEnabled;

    public HttpHouseConfigurationProvider(
            HttpTextTransport transport,
            CoreHouseMapper mapper,
            String coreBaseUrl,
            boolean demoFallbackEnabled) {
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.mapper = (mapper != null) ? mapper : new CoreHouseMapper();
        this.coreBaseUrl = normalizeBaseUrl(coreBaseUrl);
        this.demoFallbackEnabled = demoFallbackEnabled;
    }

    @Override
    public Optional<HouseHardwareConfig> getHouseConfiguration(Long houseId) {
        return getSimulationProfile(houseId).map(HouseSimulationProfile::hardware);
    }

    @Override
    public Optional<HouseHardwareConfig> getHouseConfigurationByUserId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        String url = coreBaseUrl + "/api/v1/houses/user/" + userId;
        Optional<HouseSimulationProfile> fromCore = transport.get(url)
                .map(mapper::parseHouseList)
                .filter(list -> !list.isEmpty())
                .map(List::getFirst);

        if (fromCore.isPresent()) {
            return fromCore.map(HouseSimulationProfile::hardware);
        }
        if (demoFallbackEnabled && getAllFromCore().isEmpty()) {
            return DemoHouseCatalog.findByUserId(userId).map(HouseSimulationProfile::hardware);
        }
        return Optional.empty();
    }

    @Override
    public List<HouseHardwareConfig> getAllActiveHouseConfigurations() {
        return getAllSimulationProfiles().stream()
                .map(HouseSimulationProfile::hardware)
                .toList();
    }

    @Override
    public Optional<HouseSimulationProfile> getSimulationProfile(Long houseId) {
        if (houseId == null) {
            return Optional.empty();
        }
        String url = coreBaseUrl + "/api/v1/houses/" + houseId;
        Optional<HouseSimulationProfile> direct = transport.get(url).flatMap(mapper::parseSingleHouse);
        if (direct.isPresent()) {
            return direct;
        }
        if (demoFallbackEnabled && getAllFromCore().isEmpty()) {
            return DemoHouseCatalog.findByHouseId(houseId);
        }
        return Optional.empty();
    }

    @Override
    public List<HouseSimulationProfile> getAllSimulationProfiles() {
        List<HouseSimulationProfile> fromCore = getAllFromCore();
        if (!fromCore.isEmpty()) {
            return fromCore;
        }
        if (demoFallbackEnabled) {
            log.debug("No houses retrieved from Core ({}); using configurable demo fallback house.", coreBaseUrl);
            return DemoHouseCatalog.singleHouseList();
        }
        return List.of();
    }

    private List<HouseSimulationProfile> getAllFromCore() {
        String url = coreBaseUrl + "/api/v1/houses";
        return transport.get(url)
                .map(mapper::parseHouseList)
                .orElse(List.of());
    }

    private static String normalizeBaseUrl(String raw) {
        String value = (raw == null || raw.isBlank()) ? "http://localhost:8080" : raw.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}

package EnergyCommunity.core.telemetry.client.impl;

import EnergyCommunity.core.telemetry.client.HouseConfigurationProvider;
import EnergyCommunity.core.telemetry.client.HouseSimulationProfileProvider;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-TTL caching decorator for {@link HouseConfigurationProvider} and
 * {@link HouseSimulationProfileProvider} to avoid hammering Core Energy Service
 * on every simulation tick.
 */
public class CachingHouseConfigurationProvider implements HouseConfigurationProvider, HouseSimulationProfileProvider {

    private final HouseConfigurationProvider delegate;
    private final HouseSimulationProfileProvider profileDelegate;
    private final Duration ttl;
    private final Clock clock;

    private final Map<Long, HouseSimulationProfile> byHouseCache = new ConcurrentHashMap<>();
    private final Map<Long, HouseHardwareConfig> byUserCache = new ConcurrentHashMap<>();
    private volatile List<HouseSimulationProfile> allProfilesCache = List.of();
    private volatile Instant lastListRefresh = Instant.EPOCH;

    public CachingHouseConfigurationProvider(
            HouseConfigurationProvider delegate,
            Duration ttl,
            Clock clock) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.profileDelegate = (delegate instanceof HouseSimulationProfileProvider p) ? p : null;
        this.ttl = (ttl != null && !ttl.isNegative()) ? ttl : Duration.ofSeconds(30);
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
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
        refreshAllIfExpired();
        HouseHardwareConfig cached = byUserCache.get(userId);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<HouseHardwareConfig> fetched = delegate.getHouseConfigurationByUserId(userId);
        fetched.ifPresent(cfg -> byUserCache.put(userId, cfg));
        return fetched;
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
        refreshAllIfExpired();
        HouseSimulationProfile cached = byHouseCache.get(houseId);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<HouseSimulationProfile> fetched = (profileDelegate != null)
                ? profileDelegate.getSimulationProfile(houseId)
                : delegate.getHouseConfiguration(houseId).map(CachingHouseConfigurationProvider::toDefaultProfile);
        fetched.ifPresent(this::indexProfile);
        return fetched;
    }

    @Override
    public List<HouseSimulationProfile> getAllSimulationProfiles() {
        refreshAllIfExpired();
        return allProfilesCache;
    }

    public synchronized void invalidate() {
        lastListRefresh = Instant.EPOCH;
        byHouseCache.clear();
        byUserCache.clear();
        allProfilesCache = List.of();
    }

    private void refreshAllIfExpired() {
        Instant now = Instant.now(clock);
        if (!allProfilesCache.isEmpty() && Duration.between(lastListRefresh, now).compareTo(ttl) < 0) {
            return;
        }
        synchronized (this) {
            now = Instant.now(clock);
            if (!allProfilesCache.isEmpty() && Duration.between(lastListRefresh, now).compareTo(ttl) < 0) {
                return;
            }
            List<HouseSimulationProfile> refreshed = (profileDelegate != null)
                    ? profileDelegate.getAllSimulationProfiles()
                    : delegate.getAllActiveHouseConfigurations().stream()
                            .map(CachingHouseConfigurationProvider::toDefaultProfile)
                            .toList();

            byHouseCache.clear();
            byUserCache.clear();
            refreshed.forEach(this::indexProfile);
            allProfilesCache = List.copyOf(refreshed);
            lastListRefresh = now;
        }
    }

    private void indexProfile(HouseSimulationProfile profile) {
        HouseHardwareConfig hw = profile.hardware();
        if (hw != null && hw.houseId() != null) {
            byHouseCache.put(hw.houseId(), profile);
            if (hw.userId() != null) {
                byUserCache.putIfAbsent(hw.userId(), hw);
            }
        }
    }

    private static HouseSimulationProfile toDefaultProfile(HouseHardwareConfig hw) {
        return new HouseSimulationProfile(hw, hw.houseId(), 65.0, hw.totalSolarCapacityKw());
    }
}

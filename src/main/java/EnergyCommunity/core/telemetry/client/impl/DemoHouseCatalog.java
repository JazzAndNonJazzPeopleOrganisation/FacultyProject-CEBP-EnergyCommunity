package EnergyCommunity.core.telemetry.client.impl;

import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;

import java.util.List;
import java.util.Optional;

/**
 * Provides a single configurable demo household profile when Core Energy Service
 * is unreachable or has no houses registered yet.
 */
public final class DemoHouseCatalog {

    private static final HouseSimulationProfile DEMO_HOUSE = new HouseSimulationProfile(
            new HouseHardwareConfig(
                    1L,
                    1L,
                    "Casa Timisoara Demo",
                    CoreHouseMapper.DEFAULT_LATITUDE,
                    CoreHouseMapper.DEFAULT_LONGITUDE,
                    13.5,
                    5.0,
                    6.5,
                    1,
                    1.8
            ),
            1L,
            68.0,
            6.5
    );

    private DemoHouseCatalog() {
    }

    public static HouseSimulationProfile defaultProfile() {
        return DEMO_HOUSE;
    }

    public static List<HouseSimulationProfile> singleHouseList() {
        return List.of(DEMO_HOUSE);
    }

    public static Optional<HouseSimulationProfile> findByHouseId(Long houseId) {
        return Long.valueOf(1L).equals(houseId) ? Optional.of(DEMO_HOUSE) : Optional.empty();
    }

    public static Optional<HouseSimulationProfile> findByUserId(Long userId) {
        return Long.valueOf(1L).equals(userId) ? Optional.of(DEMO_HOUSE) : Optional.empty();
    }
}

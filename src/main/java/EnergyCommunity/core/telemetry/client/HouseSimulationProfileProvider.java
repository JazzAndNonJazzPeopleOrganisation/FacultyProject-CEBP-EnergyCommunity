package EnergyCommunity.core.telemetry.client;

import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;

import java.util.List;
import java.util.Optional;

/**
 * Optional capability interface exposing enriched simulation metadata
 * (battery IDs, initial SoC, orientation/efficiency-adjusted solar capacity)
 * without altering the Stage 1 {@link HouseConfigurationProvider} contract.
 */
public interface HouseSimulationProfileProvider {

    Optional<HouseSimulationProfile> getSimulationProfile(Long houseId);

    List<HouseSimulationProfile> getAllSimulationProfiles();
}

package EnergyCommunity.core.telemetry.repository;

import EnergyCommunity.core.telemetry.model.PowerSample;

import java.time.Instant;
import java.util.List;

/**
 * Secondary time-series store for rolling telemetry power samples.
 * Populated strictly from message broker streams (never writing to PostgreSQL)
 * and queried by {@code TelemetryAggregationService} for rolling/daily metrics.
 */
public interface TelemetryTimeSeriesRepository {

    /**
     * Appends a timestamped power consumption and solar generation sample.
     *
     * @param sample The sample to record
     */
    void appendSample(PowerSample sample);

    /**
     * Retrieves chronological power samples for a house within {@code [from, to]} (inclusive).
     *
     * @param houseId Identifier of the house
     * @param from    Window start timestamp (inclusive)
     * @param to      Window end timestamp (inclusive)
     * @return Chronologically ordered list of samples
     */
    List<PowerSample> findSamples(Long houseId, Instant from, Instant to);

    /**
     * Removes samples older than the specified retention cutoff timestamp.
     *
     * @param houseId Identifier of the house
     * @param cutoff  Samples strictly before this timestamp are removed
     */
    void pruneSamplesOlderThan(Long houseId, Instant cutoff);
}

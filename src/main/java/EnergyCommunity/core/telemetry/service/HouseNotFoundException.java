package EnergyCommunity.core.telemetry.service;

/**
 * Thrown when a requested household does not exist in telemetry projections
 * or Core Energy Service hardware configuration.
 */
public class HouseNotFoundException extends RuntimeException {

    private final Long houseId;

    public HouseNotFoundException(Long houseId) {
        super("House telemetry not found for houseId=" + houseId);
        this.houseId = houseId;
    }

    public Long getHouseId() {
        return houseId;
    }
}

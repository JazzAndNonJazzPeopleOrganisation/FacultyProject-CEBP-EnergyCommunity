package EnergyCommunity.core.model;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Request payload for submitting a new PENDING battery schedule proposal")
public class BatteryProposalRequest {

    @Schema(description = "ID of the homeowner user (optional if houseId is provided)", example = "1")
    private Long userId;

    @Schema(description = "ID of the target house (optional if userId is provided and user owns a house)", example = "1")
    private Long houseId;

    @NotNull(message = "Battery action type is required")
    @Schema(description = "Type of battery schedule action", example = "SELL_TO_GRID")
    private BatteryActionType actionType;

    @Min(value = 0, message = "Battery percentage cannot be less than 0")
    @Max(value = 100, message = "Battery percentage cannot exceed 100")
    @Schema(description = "Target percentage of battery capacity (0 - 100)", example = "40")
    private Integer sellPercent;

    @Min(value = 0, message = "Battery percentage cannot be less than 0")
    @Max(value = 100, message = "Battery percentage cannot exceed 100")
    @Schema(description = "Alias for sellPercent used by MCP clients (0 - 100)", example = "40")
    private Integer batteryPercentage;

    @NotNull(message = "Execution timestamp is required")
    @Schema(description = "Scheduled execution timestamp (ISO-8601 UTC)", example = "2026-12-10T19:00:00Z")
    private Instant executeAt;

    @Schema(description = "Estimated financial profit or savings in EUR", example = "2.76")
    private Double estimatedProfit;

    @Schema(description = "Alias for estimatedProfit in EUR", example = "2.76")
    private Double estimatedProfitEur;

    @NotBlank(message = "Proposal description is required")
    @Schema(description = "Human-readable proposal summary", example = "Sell 40% of battery at 19:00 UTC")
    private String description;

    @Schema(description = "Weather and tariff correlation explanation",
            example = "Peak tariff reaches 0.46 EUR/kWh at 19:00 UTC")
    private String reasoning;

    public BatteryProposalRequest() {
    }

    public Integer resolveBatteryPercentage() {
        return sellPercent != null ? sellPercent : batteryPercentage;
    }

    public Double resolveEstimatedProfit() {
        return estimatedProfit != null ? estimatedProfit : estimatedProfitEur;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getHouseId() {
        return houseId;
    }

    public void setHouseId(Long houseId) {
        this.houseId = houseId;
    }

    public BatteryActionType getActionType() {
        return actionType;
    }

    public void setActionType(BatteryActionType actionType) {
        this.actionType = actionType;
    }

    public Integer getSellPercent() {
        return sellPercent;
    }

    public void setSellPercent(Integer sellPercent) {
        this.sellPercent = sellPercent;
    }

    public Integer getBatteryPercentage() {
        return batteryPercentage;
    }

    public void setBatteryPercentage(Integer batteryPercentage) {
        this.batteryPercentage = batteryPercentage;
    }

    public Instant getExecuteAt() {
        return executeAt;
    }

    public void setExecuteAt(Instant executeAt) {
        this.executeAt = executeAt;
    }

    public Double getEstimatedProfit() {
        return estimatedProfit;
    }

    public void setEstimatedProfit(Double estimatedProfit) {
        this.estimatedProfit = estimatedProfit;
    }

    public Double getEstimatedProfitEur() {
        return estimatedProfitEur;
    }

    public void setEstimatedProfitEur(Double estimatedProfitEur) {
        this.estimatedProfitEur = estimatedProfitEur;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getReasoning() {
        return reasoning;
    }

    public void setReasoning(String reasoning) {
        this.reasoning = reasoning;
    }
}

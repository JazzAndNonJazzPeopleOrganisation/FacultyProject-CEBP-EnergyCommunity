package EnergyCommunity.core.model;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.mcpServer.tools.model.ProposalStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "battery_proposals")
@Schema(description = "Entity representing an AI-generated battery optimization proposal stored in the Core database")
public class BatteryProposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(description = "Unique identifier of the battery proposal", example = "1", accessMode = Schema.AccessMode.READ_ONLY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "house_id", nullable = false)
    @JsonIgnore
    private House house;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id")
    @JsonIgnore
    private User user;

    @NotBlank(message = "Proposal description is required")
    @Column(nullable = false, length = 500)
    @Schema(description = "Human-readable summary of the proposed battery action", example = "Sell 40% of battery at 19:00 UTC")
    private String description;

    @Column(length = 1000)
    @Schema(description = "Explanation correlating weather forecast and dynamic electricity prices",
            example = "Evening peak tariff reaches 0.46 EUR/kWh with sufficient solar recharge expected tomorrow")
    private String reasoning;

    @NotNull(message = "Battery action type is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Schema(description = "Type of battery schedule action", example = "SELL_TO_GRID")
    private BatteryActionType actionType;

    @NotNull(message = "Battery percentage is required")
    @Min(value = 0, message = "Battery percentage cannot be less than 0")
    @Max(value = 100, message = "Battery percentage cannot exceed 100")
    @Column(nullable = false)
    @Schema(description = "Target percentage of battery capacity to allocate (0 - 100)", example = "40")
    private Integer sellPercent;

    @NotNull(message = "Execution timestamp is required")
    @Column(nullable = false)
    @Schema(description = "Scheduled execution timestamp (ISO-8601 UTC)", example = "2026-12-10T19:00:00Z")
    private Instant executeAt;

    @Column
    @Schema(description = "Estimated financial profit or savings in EUR", example = "2.76")
    private Double estimatedProfit;

    @NotNull(message = "Proposal status is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Schema(description = "Lifecycle status of the proposal", example = "PENDING")
    private ProposalStatus status = ProposalStatus.PENDING;

    @Column(nullable = false, updatable = false)
    @Schema(description = "Creation timestamp (ISO-8601 UTC)", example = "2026-12-09T20:00:00Z", accessMode = Schema.AccessMode.READ_ONLY)
    private Instant createdAt;

    public BatteryProposal() {
    }

    public BatteryProposal(House house,
                           User user,
                           String description,
                           String reasoning,
                           BatteryActionType actionType,
                           Integer sellPercent,
                           Instant executeAt,
                           Double estimatedProfit,
                           ProposalStatus status,
                           Instant createdAt) {
        this.house = house;
        this.user = user;
        this.description = description;
        this.reasoning = reasoning;
        this.actionType = actionType;
        this.sellPercent = sellPercent;
        this.executeAt = executeAt;
        this.estimatedProfit = estimatedProfit;
        this.status = status != null ? status : ProposalStatus.PENDING;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = ProposalStatus.PENDING;
        }
    }

    @JsonProperty("houseId")
    @Schema(description = "ID of the target house", example = "1")
    public Long getHouseId() {
        return house != null ? house.getId() : null;
    }

    @JsonProperty("userId")
    @Schema(description = "ID of the homeowner user", example = "1")
    public Long getUserId() {
        if (user != null) {
            return user.getId();
        }
        return (house != null && house.getUser() != null) ? house.getUser().getId() : null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public House getHouse() {
        return house;
    }

    public void setHouse(House house) {
        this.house = house;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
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

    public ProposalStatus getStatus() {
        return status;
    }

    public void setStatus(ProposalStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BatteryProposal other)) return false;
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}

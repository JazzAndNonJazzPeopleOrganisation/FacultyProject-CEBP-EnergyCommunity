package EnergyCommunity.core.telemetry.simulation.impl;

import EnergyCommunity.core.mcpServer.tools.model.BatteryActionType;
import EnergyCommunity.core.model.BatteryStatus;
import EnergyCommunity.core.telemetry.model.HouseHardwareConfig;
import EnergyCommunity.core.telemetry.model.HouseSimulationProfile;
import EnergyCommunity.core.telemetry.optimization.ActiveBatterySchedule;

import java.util.Optional;

/**
 * Pure physics model advancing household battery State of Charge (SoC) across a tick
 * while enforcing active AI {@link BatteryActionType} schedules and EV proximity overrides.
 */
public class BatteryStateModel {

    private static final double MIN_RESERVE_SOC = 15.0;
    private static final double SELF_CONSUMPTION_FLOOR_SOC = 20.0;
    private static final double MAX_TARGET_SOC = 95.0;
    private static final double POWER_DEADBAND_KW = 0.05;

    public BatteryStepResult stepBattery(
            HouseSimulationProfile profile,
            double currentSocPercent,
            double loadKw,
            double solarKw,
            double deltaHours,
            Optional<ActiveBatterySchedule> activeSchedule,
            boolean gridExportAllowed,
            boolean evApproachingHome) {
        double clampedCurrentSoc = clampSoc(currentSocPercent);
        if (profile == null || profile.hardware() == null) {
            return new BatteryStepResult(clampedCurrentSoc, 0.0, BatteryStatus.IDLE);
        }

        HouseHardwareConfig hw = profile.hardware();
        double capacityKwh = hw.totalBatteryCapacityKwh();
        double maxPowerKw = hw.maxBatteryPowerKw();
        if (capacityKwh <= 0.0 || maxPowerKw <= 0.0 || deltaHours <= 0.0) {
            BatteryStatus idleStatus = evApproachingHome ? BatteryStatus.HOLD_FOR_EV : BatteryStatus.IDLE;
            return new BatteryStepResult(clampedCurrentSoc, 0.0, idleStatus);
        }

        DispatchDecision decision = (activeSchedule != null && activeSchedule.isPresent())
                ? decideScheduledAction(activeSchedule.get(), clampedCurrentSoc, loadKw, solarKw, maxPowerKw,
                        gridExportAllowed, evApproachingHome)
                : decideDefaultSelfConsumption(clampedCurrentSoc, loadKw, solarKw, maxPowerKw, evApproachingHome);

        double deltaKwh = decision.powerKw() * deltaHours;
        double deltaSoc = (deltaKwh / capacityKwh) * 100.0;
        double nextSoc = clampSoc(clampedCurrentSoc + deltaSoc);
        return new BatteryStepResult(round3(nextSoc), round3(decision.powerKw()), decision.status());
    }

    private static DispatchDecision decideScheduledAction(
            ActiveBatterySchedule schedule,
            double soc,
            double loadKw,
            double solarKw,
            double maxPowerKw,
            boolean gridExportAllowed,
            boolean evApproachingHome) {
        BatteryActionType action = schedule.actionType();
        if (evApproachingHome || action == BatteryActionType.HOLD_FOR_EV) {
            return new DispatchDecision(0.0, BatteryStatus.HOLD_FOR_EV);
        }
        return switch (action) {
            case SELL_TO_GRID -> {
                if (!gridExportAllowed || soc <= MIN_RESERVE_SOC) {
                    yield new DispatchDecision(0.0, !gridExportAllowed ? BatteryStatus.HOLD_FOR_EV : BatteryStatus.IDLE);
                }
                yield new DispatchDecision(-maxPowerKw, BatteryStatus.DISCHARGING);
            }
            case CHARGE_FROM_SOLAR -> {
                double surplus = Math.max(0.0, solarKw - loadKw);
                if (surplus > POWER_DEADBAND_KW && soc < 100.0) {
                    yield new DispatchDecision(Math.min(surplus, maxPowerKw), BatteryStatus.CHARGING);
                }
                yield new DispatchDecision(0.0, BatteryStatus.IDLE);
            }
            case CHARGE_FROM_GRID -> {
                if (soc < MAX_TARGET_SOC) {
                    yield new DispatchDecision(maxPowerKw, BatteryStatus.CHARGING);
                }
                yield new DispatchDecision(0.0, BatteryStatus.IDLE);
            }
            case DISCHARGE_TO_HOME -> {
                double deficit = Math.max(0.0, loadKw - solarKw);
                if (deficit > POWER_DEADBAND_KW && soc > MIN_RESERVE_SOC) {
                    yield new DispatchDecision(-Math.min(deficit, maxPowerKw), BatteryStatus.DISCHARGING);
                }
                yield new DispatchDecision(0.0, BatteryStatus.IDLE);
            }
            case HOLD_FOR_EV -> new DispatchDecision(0.0, BatteryStatus.HOLD_FOR_EV);
        };
    }

    private static DispatchDecision decideDefaultSelfConsumption(
            double soc,
            double loadKw,
            double solarKw,
            double maxPowerKw,
            boolean evApproachingHome) {
        if (evApproachingHome) {
            return new DispatchDecision(0.0, BatteryStatus.HOLD_FOR_EV);
        }
        double netSolar = solarKw - loadKw;
        if (netSolar > POWER_DEADBAND_KW && soc < MAX_TARGET_SOC) {
            return new DispatchDecision(Math.min(netSolar, maxPowerKw), BatteryStatus.CHARGING);
        }
        double deficit = loadKw - solarKw;
        if (deficit > POWER_DEADBAND_KW && soc > SELF_CONSUMPTION_FLOOR_SOC) {
            return new DispatchDecision(-Math.min(deficit, maxPowerKw), BatteryStatus.DISCHARGING);
        }
        return new DispatchDecision(0.0, BatteryStatus.IDLE);
    }

    private static double clampSoc(double soc) {
        return Math.max(0.0, Math.min(100.0, soc));
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private record DispatchDecision(double powerKw, BatteryStatus status) {
    }

    public record BatteryStepResult(double nextSocPercent, double powerKw, BatteryStatus status) {
    }
}

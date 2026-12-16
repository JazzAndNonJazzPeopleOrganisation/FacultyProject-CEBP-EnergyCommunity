import { useCallback, useEffect, useState } from 'react';
import {
  BatteryStatus,
  BatteryUnit,
  HouseConfig,
  PanelOrientation,
  SolarPanelUnit,
} from '../../../domain/model/Models';
import { SettingsDependencies } from '../../ViewModelFactory';

export interface SettingsUiState {
  loading: boolean;
  config: HouseConfig | null;
  batteries: BatteryUnit[];
  solarPanels: SolarPanelUnit[];
  feedback: string | null;
  error: string | null;
}

export function useSettingsViewModel(
  deps: SettingsDependencies,
  houseId: string | null | undefined,
) {
  const [state, setState] = useState<SettingsUiState>({
    loading: false,
    config: null,
    batteries: [],
    solarPanels: [],
    feedback: null,
    error: null,
  });

  const loadHardware = useCallback(async () => {
    if (!houseId) return;
    setState((prev) => ({ ...prev, loading: true, error: null }));

    const [configRes, batRes, panelRes] = await Promise.all([
      deps.getConfig.execute(houseId),
      deps.manageHardware.getBatteries(houseId),
      deps.manageHardware.getSolarPanels(houseId),
    ]);

    setState((prev) => ({
      ...prev,
      loading: false,
      config: configRes.ok ? configRes.value : prev.config,
      batteries: batRes.ok
        ? batRes.value
        : (configRes.ok && configRes.value.batteries) || prev.batteries,
      solarPanels: panelRes.ok
        ? panelRes.value
        : (configRes.ok && configRes.value.solarPanels) || prev.solarPanels,
      error: !configRes.ok ? configRes.error.message : null,
    }));
  }, [deps, houseId]);

  useEffect(() => {
    void loadHardware();
  }, [loadHardware]);

  const onAddBattery = useCallback(
    async (
      model: string,
      capacityKwh: number,
      maxPowerKw: number,
      currentChargePercentage: number = 50,
      status: BatteryStatus = BatteryStatus.IDLE,
    ) => {
      if (!houseId) return;
      const newUnit: BatteryUnit = {
        model: model.trim() || 'Tesla Powerwall 3',
        capacityKwh: capacityKwh > 0 ? capacityKwh : 13.5,
        currentChargePercentage:
          currentChargePercentage >= 0 && currentChargePercentage <= 100
            ? currentChargePercentage
            : 50,
        maxPowerKw: maxPowerKw > 0 ? maxPowerKw : 5.0,
        status,
      };
      const res = await deps.manageHardware.addBattery(houseId, newUnit);
      if (res.ok) {
        setState((prev) => ({
          ...prev,
          batteries: [...prev.batteries, res.value],
          feedback: `Baterie adaugata: ${res.value.model}`,
          error: null,
        }));
      } else {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps.manageHardware, houseId],
  );

  const onDeleteBattery = useCallback(
    async (batteryId?: number) => {
      if (batteryId == null) return;
      const res = await deps.manageHardware.deleteBattery(batteryId);
      if (res.ok) {
        setState((prev) => ({
          ...prev,
          batteries: prev.batteries.filter((b) => b.id !== batteryId),
          feedback: 'Baterie stearsa',
          error: null,
        }));
      } else {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps.manageHardware],
  );

  const onAddSolarPanel = useCallback(
    async (
      model: string,
      maxCapacityKw: number,
      orientation: PanelOrientation,
      efficiency: number = 20.0,
    ) => {
      if (!houseId) return;
      const newPanel: SolarPanelUnit = {
        model: model.trim() || 'SunPower Maxeon 6',
        maxCapacityKw: maxCapacityKw > 0 ? maxCapacityKw : 6.0,
        efficiency: efficiency > 0 ? efficiency : 20.0,
        orientation,
      };
      const res = await deps.manageHardware.addSolarPanel(houseId, newPanel);
      if (res.ok) {
        setState((prev) => ({
          ...prev,
          solarPanels: [...prev.solarPanels, res.value],
          feedback: `Panou solar adaugat: ${res.value.model}`,
          error: null,
        }));
      } else {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps.manageHardware, houseId],
  );

  const onDeleteSolarPanel = useCallback(
    async (panelId?: number) => {
      if (panelId == null) return;
      const res = await deps.manageHardware.deleteSolarPanel(panelId);
      if (res.ok) {
        setState((prev) => ({
          ...prev,
          solarPanels: prev.solarPanels.filter((p) => p.id !== panelId),
          feedback: 'Panou solar sters',
          error: null,
        }));
      } else {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps.manageHardware],
  );

  return {
    state,
    onRefresh: loadHardware,
    onAddBattery,
    onDeleteBattery,
    onAddSolarPanel,
    onDeleteSolarPanel,
  };
}

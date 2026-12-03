import { useCallback, useEffect, useState } from 'react';
import { HouseConfig, SimulationStatus } from '../../../domain/model/Models';
import { AdminRepository } from '../../../domain/repository/Repositories';

export interface AdminHousesUiState {
  isLoading: boolean;
  isSubmitting: boolean;
  houses: HouseConfig[];
  simulation: SimulationStatus | null;
  error: string | null;
}

export function useAdminHousesViewModel(adminRepository: AdminRepository, enabled: boolean) {
  const [state, setState] = useState<AdminHousesUiState>({
    isLoading: false,
    isSubmitting: false,
    houses: [],
    simulation: null,
    error: null,
  });

  const loadData = useCallback(async () => {
    if (!enabled) return;
    setState((prev) => ({ ...prev, isLoading: true, error: null }));
    const [housesRes, simRes] = await Promise.all([
      adminRepository.listHouses(),
      adminRepository.getSimulationStatus
        ? adminRepository.getSimulationStatus()
        : Promise.resolve(null),
    ]);

    setState((prev) => ({
      ...prev,
      isLoading: false,
      houses: housesRes.ok ? housesRes.value : prev.houses,
      simulation: simRes && simRes.ok ? simRes.value : prev.simulation,
      error: !housesRes.ok
        ? housesRes.error.message
        : simRes && !simRes.ok
          ? simRes.error.message
          : null,
    }));
  }, [adminRepository, enabled]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const onCreateHouse = useCallback(
    async (
      name: string,
      address: string,
      ownerId: string,
      latitude: number,
      longitude: number,
    ) => {
      if (!adminRepository.createHouseForUser && !adminRepository.createHouse) return;
      setState((prev) => ({ ...prev, isSubmitting: true, error: null }));
      const config: HouseConfig = {
        houseId: '0',
        ownerId: ownerId.trim() || '1',
        name: name.trim(),
        address: address.trim(),
        location: { latitude, longitude },
        batteryCapacityKwh: 10,
        solarPanelCount: 4,
      };
      const res = adminRepository.createHouseForUser
        ? await adminRepository.createHouseForUser(config.ownerId, config)
        : await adminRepository.createHouse!(config);

      if (res.ok) {
        await loadData();
        setState((prev) => ({ ...prev, isSubmitting: false }));
      } else {
        setState((prev) => ({ ...prev, isSubmitting: false, error: res.error.message }));
      }
    },
    [adminRepository, loadData],
  );

  const onDeleteHouse = useCallback(
    async (houseId: string) => {
      if (!adminRepository.deleteHouse) return;
      setState((prev) => ({ ...prev, isSubmitting: true, error: null }));
      const res = await adminRepository.deleteHouse(houseId);
      if (res.ok) {
        await loadData();
        setState((prev) => ({ ...prev, isSubmitting: false }));
      } else {
        setState((prev) => ({ ...prev, isSubmitting: false, error: res.error.message }));
      }
    },
    [adminRepository, loadData],
  );

  const onToggleSimulation = useCallback(async () => {
    const running = state.simulation?.running ?? false;
    setState((prev) => ({ ...prev, isSubmitting: true, error: null }));
    const res = running
      ? await adminRepository.stopSimulation?.()
      : await adminRepository.startSimulation?.(5);
    if (res && res.ok) {
      setState((prev) => ({ ...prev, isSubmitting: false, simulation: res.value }));
    } else if (res && !res.ok) {
      setState((prev) => ({ ...prev, isSubmitting: false, error: res.error.message }));
    } else {
      setState((prev) => ({ ...prev, isSubmitting: false }));
    }
  }, [adminRepository, state.simulation]);

  return {
    state,
    onRefresh: loadData,
    onCreateHouse,
    onDeleteHouse,
    onToggleSimulation,
  };
}

import { useCallback, useEffect, useState } from 'react';
import {
  AggregatedMetrics,
  BatteryProposal,
  GeoPoint,
  HouseConfig,
  HouseStatus,
  ProximityEvent,
} from '../../../domain/model/Models';
import { ProximitySnapshot } from '../../../geolocation/Geolocation';
import { offsetGeoPoint } from '../../../geolocation/impl/DeviceGeolocation';
import { HomeDependencies } from '../../ViewModelFactory';

const GEOFENCE_RADIUS_METERS = 1500;
const FALLBACK_HOME: GeoPoint = { latitude: 45.7489, longitude: 21.2087 };

export interface UserHomeUiState {
  loading: boolean;
  status: HouseStatus | null;
  config: HouseConfig | null;
  metrics: AggregatedMetrics | null;
  proposals: BatteryProposal[];
  proximitySnapshot: ProximitySnapshot | null;
  isSimulatingRoute: boolean;
  proximityNotification: string | null;
  error: string | null;
}

export function useUserHomeViewModel(
  deps: HomeDependencies,
  houseId: string | null | undefined,
) {
  const [state, setState] = useState<UserHomeUiState>({
    loading: false,
    status: null,
    config: null,
    metrics: null,
    proposals: [],
    proximitySnapshot: null,
    isSimulatingRoute: false,
    proximityNotification: null,
    error: null,
  });

  const loadDashboard = useCallback(async () => {
    if (!houseId) return;
    setState((prev) => ({ ...prev, loading: true, error: null }));

    const [statusRes, configRes, metricsRes] = await Promise.all([
      deps.getStatus.execute(houseId),
      deps.getConfig.execute(houseId),
      deps.getMetrics.execute(houseId),
    ]);

    setState((prev) => ({
      ...prev,
      loading: false,
      status: statusRes.ok ? statusRes.value : prev.status,
      config: configRes.ok ? configRes.value : prev.config,
      metrics: metricsRes.ok ? metricsRes.value : prev.metrics,
      error: !statusRes.ok ? statusRes.error.message : null,
    }));
  }, [deps, houseId]);

  useEffect(() => {
    if (!houseId) {
      setState({
        loading: false,
        status: null,
        config: null,
        metrics: null,
        proposals: [],
        proximitySnapshot: null,
        isSimulatingRoute: false,
        proximityNotification: null,
        error: null,
      });
      return;
    }

    let active = true;
    void loadDashboard();

    const unsubProposals = deps.observeProposals.execute(houseId).subscribe((list) => {
      if (!active) return;
      setState((prev) => ({ ...prev, proposals: list }));
    });

    return () => {
      active = false;
      unsubProposals();
    };
  }, [deps, houseId, loadDashboard]);

  // Monitorizare GPS + Geofence 1.5 km si notificare automata catre backend la schimbare stare
  useEffect(() => {
    if (!houseId) return;
    let active = true;
    const homeLocation = state.config?.location ?? FALLBACK_HOME;

    const unsubEvents = deps.proximityDetector
      .observe(homeLocation, GEOFENCE_RADIUS_METERS)
      .subscribe((event) => {
        if (!active) return;
        void deps.notifyProximity.execute(houseId, event).then((res) => {
          if (!active) return;
          const label =
            event === ProximityEvent.APPROACHING_HOME
              ? 'Notificare trimisa: APPROACHING_HOME (Baterie rezervata pentru EV)'
              : 'Notificare trimisa: LEFT_HOME_AREA (Optimizare retea activa)';
          setState((prev) => ({
            ...prev,
            proximityNotification: res.ok
              ? label
              : `${label} (cache local - backend indisponibil)`,
            status: prev.status
              ? {
                  ...prev.status,
                  evApproachingHome: event === ProximityEvent.APPROACHING_HOME,
                }
              : null,
          }));
        });
      });

    const unsubSnapshot = deps.proximityDetector.observeSnapshot
      ? deps.proximityDetector
          .observeSnapshot(homeLocation, GEOFENCE_RADIUS_METERS)
          .subscribe((snapshot) => {
            if (!active) return;
            setState((prev) => ({
              ...prev,
              proximitySnapshot: snapshot,
              isSimulatingRoute: deps.locationProvider.isSimulationActive?.() ?? false,
            }));
          })
      : () => {};

    return () => {
      active = false;
      unsubEvents();
      unsubSnapshot();
    };
  }, [deps, houseId, state.config?.location?.latitude, state.config?.location?.longitude]);

  const onAccept = useCallback(
    async (id: string) => {
      const res = await deps.accept.execute(id);
      if (!res.ok) {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps],
  );

  const onReject = useCallback(
    async (id: string) => {
      const res = await deps.reject.execute(id);
      if (!res.ok) {
        setState((prev) => ({ ...prev, error: res.error.message }));
      }
    },
    [deps],
  );

  const onSimulateApproaching = useCallback(() => {
    const home = state.config?.location ?? FALLBACK_HOME;
    // Pozitionam vehiculul la 650m de casa (in interiorul razei de 1500m)
    deps.locationProvider.setSimulatedLocation?.(offsetGeoPoint(home, 650));
    setState((prev) => ({ ...prev, isSimulatingRoute: false }));
  }, [deps.locationProvider, state.config?.location]);

  const onSimulateLeaving = useCallback(() => {
    const home = state.config?.location ?? FALLBACK_HOME;
    // Pozitionam vehiculul la 2600m de casa (in afara razei de 1500m)
    deps.locationProvider.setSimulatedLocation?.(offsetGeoPoint(home, 2600));
    setState((prev) => ({ ...prev, isSimulatingRoute: false }));
  }, [deps.locationProvider, state.config?.location]);

  const onToggleRouteSimulation = useCallback(() => {
    const home = state.config?.location ?? FALLBACK_HOME;
    const currentlyActive = deps.locationProvider.isSimulationActive?.() ?? false;
    if (currentlyActive) {
      deps.locationProvider.stopSimulation?.();
      setState((prev) => ({ ...prev, isSimulatingRoute: false }));
    } else {
      deps.locationProvider.startSimulatedApproach?.(home, 2800);
      setState((prev) => ({ ...prev, isSimulatingRoute: true }));
    }
  }, [deps.locationProvider, state.config?.location]);

  return {
    state,
    onRefresh: loadDashboard,
    onAccept,
    onReject,
    onSimulateApproaching,
    onSimulateLeaving,
    onToggleRouteSimulation,
  };
}

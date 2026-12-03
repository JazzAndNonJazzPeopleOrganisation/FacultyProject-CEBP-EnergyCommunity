import { useCallback, useEffect, useState } from 'react';
import { Forecast, GeoPoint } from '../../../domain/model/Models';
import { ForecastDependencies } from '../../ViewModelFactory';

const DEFAULT_LOCATION: GeoPoint = { latitude: 45.7489, longitude: 21.2087 };

export interface ForecastUiState {
  loading: boolean;
  forecast: Forecast | null;
  peakSolarWm2: number;
  peakPriceEur: number;
  lowestPriceEur: number;
  error: string | null;
}

export function useForecastViewModel(
  deps: ForecastDependencies,
  houseId: string | null | undefined,
) {
  const [state, setState] = useState<ForecastUiState>({
    loading: false,
    forecast: null,
    peakSolarWm2: 0,
    peakPriceEur: 0,
    lowestPriceEur: 0,
    error: null,
  });

  const loadForecast = useCallback(async () => {
    setState((prev) => ({ ...prev, loading: true, error: null }));
    let location = DEFAULT_LOCATION;

    if (houseId) {
      const configRes = await deps.getConfig.execute(houseId);
      if (configRes.ok && configRes.value.location) {
        location = configRes.value.location;
      }
    }

    const res = await deps.getForecast.execute(location);
    if (!res.ok) {
      setState((prev) => ({ ...prev, loading: false, error: res.error.message }));
      return;
    }

    const pts = res.value.points;
    const peakSolarWm2 =
      pts.length > 0 ? Math.max(...pts.map((p) => p.solarRadiationWm2)) : 0;
    const peakPriceEur =
      pts.length > 0 ? Math.max(...pts.map((p) => p.pricePerKwh)) : 0;
    const lowestPriceEur =
      pts.length > 0 ? Math.min(...pts.map((p) => p.pricePerKwh)) : 0;

    setState({
      loading: false,
      forecast: res.value,
      peakSolarWm2,
      peakPriceEur,
      lowestPriceEur,
      error: null,
    });
  }, [deps, houseId]);

  useEffect(() => {
    void loadForecast();
  }, [loadForecast]);

  return { state, onRefresh: loadForecast };
}

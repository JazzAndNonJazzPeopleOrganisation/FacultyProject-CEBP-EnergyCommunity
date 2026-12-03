import React from 'react';
import {
  ActivityIndicator,
  FlatList,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
  useColorScheme,
} from 'react-native';
import { ForecastPoint } from '../../../domain/model/Models';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';
import { Typography } from '../../theme/Type';
import { ForecastUiState } from './ForecastViewModel';

export interface ForecastScreenProps {
  state: ForecastUiState;
  onRefresh: () => void;
}

function formatHour(isoTime: string): string {
  try {
    const date = new Date(isoTime);
    const hours = String(date.getHours()).padStart(2, '0');
    const mins = String(date.getMinutes()).padStart(2, '0');
    return `${hours}:${mins}`;
  } catch {
    return isoTime;
  }
}

export const ForecastScreen: React.FC<ForecastScreenProps> = ({
  state,
  onRefresh,
}) => {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;
  const maxSolar = Math.max(1, state.peakSolarWm2);
  const maxPrice = Math.max(0.01, state.peakPriceEur);

  const renderItem = ({ item }: { item: ForecastPoint }) => {
    const isPeakPrice = item.pricePerKwh >= state.peakPriceEur * 0.85;
    const solarPercent = Math.min(100, Math.round((item.solarRadiationWm2 / maxSolar) * 100));
    const pricePercent = Math.min(100, Math.round((item.pricePerKwh / maxPrice) * 100));

    return (
      <View
        style={[
          styles.rowCard,
          {
            backgroundColor: colorScheme.surfaceVariant,
            borderColor: isPeakPrice ? colorScheme.primary : 'transparent',
          },
        ]}
      >
        <View style={styles.hourCol}>
          <Text style={[styles.hourText, { color: colorScheme.onSurface }]}>
            {formatHour(item.time)}
          </Text>
          {isPeakPrice ? (
            <Text style={[styles.peakTag, { color: colorScheme.primary }]}>
              VARF TARIF
            </Text>
          ) : null}
        </View>

        <View style={styles.barsCol}>
          <View style={styles.barGroup}>
            <View style={styles.barHeader}>
              <Text style={[styles.barLabel, { color: colorScheme.secondary }]}>
                Radiatie Solara
              </Text>
              <Text style={[styles.barValue, { color: colorScheme.onSurface }]}>
                {Math.round(item.solarRadiationWm2)} W/m2
              </Text>
            </View>
            <View style={styles.barTrack}>
              <View
                style={[
                  styles.barFill,
                  {
                    width: `${solarPercent}%`,
                    backgroundColor: colorScheme.tertiary,
                  },
                ]}
              />
            </View>
          </View>

          <View style={styles.barGroup}>
            <View style={styles.barHeader}>
              <Text style={[styles.barLabel, { color: colorScheme.secondary }]}>
                Tarif Retea
              </Text>
              <Text
                style={[
                  styles.barValue,
                  {
                    color: isPeakPrice ? colorScheme.primary : colorScheme.onSurface,
                  },
                ]}
              >
                {item.pricePerKwh.toFixed(2)} EUR/kWh
              </Text>
            </View>
            <View style={styles.barTrack}>
              <View
                style={[
                  styles.barFill,
                  {
                    width: `${pricePercent}%`,
                    backgroundColor: colorScheme.primary,
                  },
                ]}
              />
            </View>
          </View>
        </View>
      </View>
    );
  };

  return (
    <View style={[styles.container, { backgroundColor: colorScheme.background }]}>
      <View style={styles.headerRow}>
        <View>
          <Text style={[Typography.titleLarge, { color: colorScheme.onBackground }]}>
            Prognoza 24h Solar & Tarife
          </Text>
          <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
            {state.forecast?.regionName ?? 'Coordonate locuinta'}{' '}
            {state.forecast?.latitude != null
              ? `(${state.forecast.latitude.toFixed(3)}, ${state.forecast.longitude?.toFixed(3)})`
              : ''}
          </Text>
        </View>
        <TouchableOpacity
          onPress={onRefresh}
          style={[styles.refreshBtn, { borderColor: colorScheme.outline }]}
        >
          <Text style={[styles.refreshText, { color: colorScheme.primary }]}>
            Reincarca
          </Text>
        </TouchableOpacity>
      </View>

      <View style={styles.summaryRow}>
        <View style={[styles.summaryBox, { backgroundColor: colorScheme.surfaceVariant }]}>
          <Text style={[styles.summaryLabel, { color: colorScheme.secondary }]}>
            Varf Solar
          </Text>
          <Text style={[styles.summaryValue, { color: colorScheme.onSurface }]}>
            {Math.round(state.peakSolarWm2)} W/m2
          </Text>
        </View>
        <View style={[styles.summaryBox, { backgroundColor: colorScheme.surfaceVariant }]}>
          <Text style={[styles.summaryLabel, { color: colorScheme.secondary }]}>
            Tarif Maxim
          </Text>
          <Text style={[styles.summaryValue, { color: colorScheme.primary }]}>
            {state.peakPriceEur.toFixed(2)} EUR
          </Text>
        </View>
        <View style={[styles.summaryBox, { backgroundColor: colorScheme.surfaceVariant }]}>
          <Text style={[styles.summaryLabel, { color: colorScheme.secondary }]}>
            Tarif Minim
          </Text>
          <Text style={[styles.summaryValue, { color: colorScheme.onSurface }]}>
            {state.lowestPriceEur.toFixed(2)} EUR
          </Text>
        </View>
      </View>

      {state.loading ? (
        <ActivityIndicator size="large" color={colorScheme.primary} />
      ) : null}

      {state.error ? (
        <Text style={[styles.errorText, { color: colorScheme.error }]}>
          {state.error}
        </Text>
      ) : null}

      <FlatList
        data={state.forecast?.points ?? []}
        keyExtractor={(item, idx) => `${item.time}-${idx}`}
        renderItem={renderItem}
        contentContainerStyle={styles.listContent}
      />
    </View>
  );
};

const styles = StyleSheet.create({
  container: {
    flex: 1,
    paddingHorizontal: 16,
    paddingTop: 16,
  },
  headerRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: 12,
  },
  subtitle: {
    fontSize: 12,
    marginTop: 2,
  },
  refreshBtn: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 16,
    borderWidth: 1,
  },
  refreshText: {
    fontSize: 12,
    fontWeight: '600',
  },
  summaryRow: {
    flexDirection: 'row',
    gap: 8,
    marginBottom: 12,
  },
  summaryBox: {
    flex: 1,
    padding: 10,
    borderRadius: 10,
    alignItems: 'center',
  },
  summaryLabel: {
    fontSize: 11,
  },
  summaryValue: {
    fontSize: 15,
    fontWeight: '700',
    marginTop: 2,
  },
  errorText: {
    marginBottom: 8,
    fontSize: 13,
  },
  listContent: {
    gap: 8,
    paddingBottom: 24,
  },
  rowCard: {
    flexDirection: 'row',
    padding: 12,
    borderRadius: 12,
    borderWidth: 1,
    gap: 12,
    alignItems: 'center',
  },
  hourCol: {
    width: 68,
    alignItems: 'center',
  },
  hourText: {
    fontSize: 16,
    fontWeight: '700',
  },
  peakTag: {
    fontSize: 9,
    fontWeight: '700',
    marginTop: 2,
  },
  barsCol: {
    flex: 1,
    gap: 6,
  },
  barGroup: {
    gap: 2,
  },
  barHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  barLabel: {
    fontSize: 11,
  },
  barValue: {
    fontSize: 12,
    fontWeight: '600',
  },
  barTrack: {
    width: '100%',
    height: 6,
    borderRadius: 3,
    backgroundColor: '#CFC8D8',
    overflow: 'hidden',
  },
  barFill: {
    height: '100%',
    borderRadius: 3,
  },
});

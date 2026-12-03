import React from 'react';
import {
  ActivityIndicator,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
} from 'react-native';
import { EvProximityCard } from '../../common/components/EvProximityCard';
import { useAppTheme } from '../../theme/ThemeContext';
import { Typography } from '../../theme/Type';
import { UserHomeUiState } from './UserHomeViewModel';

export interface UserHomeScreenProps {
  userName: string;
  state: UserHomeUiState;
  onRefresh: () => void;
  onAcceptProposal: (proposalId: string) => void;
  onRejectProposal: (proposalId: string) => void;
  onSimulateApproaching: () => void;
  onSimulateLeaving: () => void;
  onToggleRouteSimulation: () => void;
  onOpenProposalsTab: () => void;
}

export const UserHomeScreen: React.FC<UserHomeScreenProps> = ({
  userName,
  state,
  onRefresh,
  onAcceptProposal,
  onRejectProposal,
  onSimulateApproaching,
  onSimulateLeaving,
  onToggleRouteSimulation,
  onOpenProposalsTab,
}) => {
  const { colorScheme } = useAppTheme();

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <View style={styles.headerRow}>
        <View style={styles.headerText}>
          <Text style={[Typography.titleLarge, { color: colorScheme.onBackground }]}>
            Hello, {userName}
          </Text>
          <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
            {state.config?.name ?? 'Community House'} —{' '}
            {state.config?.address ?? 'Timisoara'}
          </Text>
        </View>
        <TouchableOpacity
          onPress={onRefresh}
          style={[styles.refreshBtn, { borderColor: colorScheme.outline }]}
        >
          <Text style={[styles.refreshText, { color: colorScheme.primary }]}>
            Refresh
          </Text>
        </TouchableOpacity>
      </View>

      {state.loading ? (
        <ActivityIndicator size="large" color={colorScheme.primary} />
      ) : null}

      {state.error ? (
        <Text style={[styles.errorText, { color: colorScheme.error }]}>
          {state.error}
        </Text>
      ) : null}

      {/* Card Stare Live Telemetrie */}
      {state.status ? (
        <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
          <View style={styles.cardHeader}>
            <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
              Live Energy Status
            </Text>
            <Text style={[styles.capacityBadge, { color: colorScheme.primary }]}>
              {state.status.batteryCapacityKwh ?? state.config?.batteryCapacityKwh ?? 0} kWh
            </Text>
          </View>

          <View style={styles.progressBarBg}>
            <View
              style={[
                styles.progressBarFill,
                {
                  width: `${Math.min(100, Math.max(0, state.status.batteryLevelPercent))}%`,
                  backgroundColor: colorScheme.primary,
                },
              ]}
            />
          </View>

          <View style={styles.metricsGrid}>
            <View style={[styles.metricBox, { backgroundColor: colorScheme.surface }]}>
              <Text style={[styles.metricLabel, { color: colorScheme.secondary }]}>
                Battery Level
              </Text>
              <Text style={[styles.metricValue, { color: colorScheme.onSurface }]}>
                {state.status.batteryLevelPercent}%
              </Text>
            </View>

            <View style={[styles.metricBox, { backgroundColor: colorScheme.surface }]}>
              <Text style={[styles.metricLabel, { color: colorScheme.secondary }]}>
                Solar Production
              </Text>
              <Text style={[styles.metricValue, { color: colorScheme.primary }]}>
                {state.status.currentSolarProductionKw} kW
              </Text>
            </View>

            <View style={[styles.metricBox, { backgroundColor: colorScheme.surface }]}>
              <Text style={[styles.metricLabel, { color: colorScheme.secondary }]}>
                Current Usage
              </Text>
              <Text style={[styles.metricValue, { color: colorScheme.onSurface }]}>
                {state.status.currentConsumptionKw} kW
              </Text>
            </View>
          </View>
        </View>
      ) : null}

      {/* Card Geolocatie & EV Proximity (Cerinta Member 4) */}
      <EvProximityCard
        snapshot={state.proximitySnapshot}
        evApproachingBackendFlag={state.status?.evApproachingHome}
        isSimulatingRoute={state.isSimulatingRoute}
        notificationStatus={state.proximityNotification}
        onSimulateApproaching={onSimulateApproaching}
        onSimulateLeaving={onSimulateLeaving}
        onToggleRouteSimulation={onToggleRouteSimulation}
      />

      {/* Metrici Agregate 24h */}
      {state.metrics ? (
        <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
          <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
            24h Energy Summary
          </Text>
          <View style={styles.metricsGrid}>
            <View style={[styles.metricBox, { backgroundColor: colorScheme.surface }]}>
              <Text style={[styles.metricLabel, { color: colorScheme.secondary }]}>
                Total Solar
              </Text>
              <Text style={[styles.metricValueSmall, { color: colorScheme.onSurface }]}>
                {state.metrics.totalSolarProductionKwh.toFixed(1)} kWh
              </Text>
            </View>
            <View style={[styles.metricBox, { backgroundColor: colorScheme.surface }]}>
              <Text style={[styles.metricLabel, { color: colorScheme.secondary }]}>
                Total Usage
              </Text>
              <Text style={[styles.metricValueSmall, { color: colorScheme.onSurface }]}>
                {state.metrics.totalConsumptionKwh.toFixed(1)} kWh
              </Text>
            </View>
            <View style={[styles.metricBox, { backgroundColor: colorScheme.surface }]}>
              <Text style={[styles.metricLabel, { color: colorScheme.secondary }]}>
                Net Balance
              </Text>
              <Text
                style={[
                  styles.metricValueSmall,
                  {
                    color:
                      state.metrics.netEnergyBalanceKwh >= 0
                        ? colorScheme.primary
                        : colorScheme.error,
                  },
                ]}
              >
                {state.metrics.netEnergyBalanceKwh >= 0 ? '+' : ''}
                {state.metrics.netEnergyBalanceKwh.toFixed(1)} kWh
              </Text>
            </View>
          </View>
        </View>
      ) : null}
    </ScrollView>
  );
};

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  content: {
    paddingHorizontal: 16,
    paddingTop: 44,
    paddingBottom: 28,
    gap: 14,
  },
  headerRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: 8,
  },
  headerText: {
    flex: 1,
  },
  subtitle: {
    fontSize: 13,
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
  errorText: {
    fontSize: 13,
  },
  card: {
    width: '100%',
    padding: 14,
    borderRadius: 12,
    gap: 10,
  },
  cardHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  capacityBadge: {
    fontSize: 13,
    fontWeight: '700',
  },
  progressBarBg: {
    width: '100%',
    height: 10,
    borderRadius: 5,
    backgroundColor: '#CFC8D8',
    overflow: 'hidden',
  },
  progressBarFill: {
    height: '100%',
    borderRadius: 5,
  },
  metricsGrid: {
    flexDirection: 'row',
    gap: 8,
  },
  metricBox: {
    flex: 1,
    padding: 10,
    borderRadius: 10,
    alignItems: 'center',
    gap: 2,
  },
  metricLabel: {
    fontSize: 11,
  },
  metricValue: {
    fontSize: 18,
    fontWeight: '700',
  },
  metricValueSmall: {
    fontSize: 15,
    fontWeight: '700',
  },
  sectionHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginTop: 4,
  },
  emptyCard: {
    padding: 14,
    borderRadius: 12,
    borderWidth: 1,
    alignItems: 'center',
  },
  proposalCard: {
    width: '100%',
    padding: 12,
    borderRadius: 12,
    gap: 6,
  },
  profitText: {
    fontSize: 13,
    fontWeight: '700',
  },
  actionsRow: {
    flexDirection: 'row',
    gap: 8,
    marginTop: 4,
  },
  primaryButton: {
    paddingHorizontal: 16,
    paddingVertical: 8,
    borderRadius: 18,
  },
  outlinedButton: {
    paddingHorizontal: 16,
    paddingVertical: 8,
    borderRadius: 18,
    borderWidth: 1,
  },
});

import React from 'react';
import { StyleSheet, Text, TouchableOpacity, View, useColorScheme } from 'react-native';
import { ProximityEvent } from '../../../domain/model/Models';
import { ProximitySnapshot } from '../../../geolocation/Geolocation';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';
import { Typography } from '../../theme/Type';

export interface EvProximityCardProps {
  snapshot: ProximitySnapshot | null;
  evApproachingBackendFlag?: boolean;
  isSimulatingRoute: boolean;
  notificationStatus: string | null;
  onSimulateApproaching: () => void;
  onSimulateLeaving: () => void;
  onToggleRouteSimulation: () => void;
}

export const EvProximityCard: React.FC<EvProximityCardProps> = ({
  snapshot,
  evApproachingBackendFlag,
  isSimulatingRoute,
  notificationStatus,
  onSimulateApproaching,
  onSimulateLeaving,
  onToggleRouteSimulation,
}) => {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;
  const isApproaching =
    snapshot?.isInsideGeofence ?? evApproachingBackendFlag ?? false;

  const distanceText =
    snapshot != null
      ? snapshot.distanceMeters >= 1000
        ? `${(snapshot.distanceMeters / 1000).toFixed(2)} km`
        : `${snapshot.distanceMeters} m`
      : 'Se calculeaza...';

  return (
    <View
      style={[
        styles.card,
        {
          backgroundColor: colorScheme.surfaceVariant,
          borderColor: isApproaching ? colorScheme.primary : colorScheme.outline,
        },
      ]}
    >
      <View style={styles.headerRow}>
        <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
          Geolocatie & Proximitate EV
        </Text>
        <View
          style={[
            styles.statusBadge,
            {
              backgroundColor: isApproaching
                ? colorScheme.primary
                : colorScheme.surface,
            },
          ]}
        >
          <Text
            style={[
              styles.statusBadgeText,
              {
                color: isApproaching
                  ? colorScheme.onPrimary
                  : colorScheme.onSurface,
              },
            ]}
          >
            {isApproaching ? 'APPROACHING HOME (HOLD EV)' : 'OUTSIDE GEOFENCE'}
          </Text>
        </View>
      </View>

      <Text style={[styles.detailText, { color: colorScheme.onSurface }]}>
        Distanta fata de casa: <Text style={styles.bold}>{distanceText}</Text> (Raza Geofence:{' '}
        {snapshot ? `${(snapshot.radiusMeters / 1000).toFixed(1)} km` : '1.5 km'})
      </Text>

      {snapshot ? (
        <Text style={[styles.coordText, { color: colorScheme.secondary }]}>
          GPS EV: {snapshot.currentLocation.latitude.toFixed(4)},{' '}
          {snapshot.currentLocation.longitude.toFixed(4)} | Casa:{' '}
          {snapshot.homeLocation.latitude.toFixed(4)},{' '}
          {snapshot.homeLocation.longitude.toFixed(4)}
        </Text>
      ) : null}

      <Text style={[styles.ruleText, { color: colorScheme.onSurface }]}>
        {isApproaching
          ? 'Bateria este rezervata pentru incarcarea vehiculului electric (vanzarea in retea suspendata).'
          : 'Vehiculul este departe de casa. Agentul AI poate programa vanzarea surplusului in retea.'}
      </Text>

      {notificationStatus ? (
        <Text style={[styles.notifyText, { color: colorScheme.primary }]}>
          {notificationStatus}
        </Text>
      ) : null}

      <View style={styles.controlsRow}>
        <TouchableOpacity
          onPress={onSimulateApproaching}
          style={[styles.actionBtn, { backgroundColor: colorScheme.primary }]}
        >
          <Text style={[styles.actionBtnText, { color: colorScheme.onPrimary }]}>
            Simuleaza Apropiere (&lt;1.5km)
          </Text>
        </TouchableOpacity>

        <TouchableOpacity
          onPress={onSimulateLeaving}
          style={[styles.outlinedBtn, { borderColor: colorScheme.outline }]}
        >
          <Text style={[styles.outlinedBtnText, { color: colorScheme.onSurface }]}>
            Simuleaza Plecare (&gt;2.5km)
          </Text>
        </TouchableOpacity>
      </View>

      <TouchableOpacity
        onPress={onToggleRouteSimulation}
        style={[
          styles.routeBtn,
          {
            borderColor: colorScheme.primary,
            backgroundColor: isSimulatingRoute
              ? colorScheme.primary
              : colorScheme.surface,
          },
        ]}
      >
        <Text
          style={[
            styles.routeBtnText,
            {
              color: isSimulatingRoute
                ? colorScheme.onPrimary
                : colorScheme.primary,
            },
          ]}
        >
          {isSimulatingRoute
            ? 'Opreste Traseul GPS Automat'
            : 'Porneste Traseu GPS Automat (2.8 km -> Casa)'}
        </Text>
      </TouchableOpacity>
    </View>
  );
};

const styles = StyleSheet.create({
  card: {
    width: '100%',
    padding: 14,
    borderRadius: 12,
    borderWidth: 1,
    gap: 8,
  },
  headerRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: 6,
  },
  statusBadge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 12,
  },
  statusBadgeText: {
    fontSize: 11,
    fontWeight: '700',
  },
  detailText: {
    fontSize: 14,
  },
  bold: {
    fontWeight: '700',
  },
  coordText: {
    fontSize: 12,
  },
  ruleText: {
    fontSize: 13,
    lineHeight: 18,
  },
  notifyText: {
    fontSize: 12,
    fontWeight: '600',
  },
  controlsRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    marginTop: 4,
  },
  actionBtn: {
    flex: 1,
    minWidth: 140,
    paddingVertical: 8,
    paddingHorizontal: 10,
    borderRadius: 16,
    alignItems: 'center',
  },
  actionBtnText: {
    fontSize: 12,
    fontWeight: '600',
  },
  outlinedBtn: {
    flex: 1,
    minWidth: 140,
    paddingVertical: 8,
    paddingHorizontal: 10,
    borderRadius: 16,
    borderWidth: 1,
    alignItems: 'center',
  },
  outlinedBtnText: {
    fontSize: 12,
    fontWeight: '600',
  },
  routeBtn: {
    width: '100%',
    paddingVertical: 9,
    paddingHorizontal: 12,
    borderRadius: 16,
    borderWidth: 1,
    alignItems: 'center',
    marginTop: 2,
  },
  routeBtnText: {
    fontSize: 12,
    fontWeight: '700',
  },
});

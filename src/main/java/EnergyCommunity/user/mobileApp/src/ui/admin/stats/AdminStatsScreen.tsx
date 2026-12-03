import React from 'react';
import { ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { User, UserRole } from '../../../domain/model/Models';
import { useAppTheme } from '../../theme/ThemeContext';
import { AdminHousesUiState } from '../houses/AdminHousesViewModel';

export interface AdminStatsScreenProps {
  users: User[];
  houses: AdminHousesUiState['houses'];
  onRefresh: () => void;
  onLogout: () => void;
}

export const AdminStatsScreen: React.FC<AdminStatsScreenProps> = ({
  users,
  houses,
  onRefresh,
  onLogout,
}) => {
  const { colorScheme } = useAppTheme();

  const totalUsers = users.length;
  const adminCount = users.filter((u) => u.role === UserRole.ADMIN).length;
  const memberCount = totalUsers - adminCount;

  const totalHouses = houses.length;
  const totalBatteryKwh = houses.reduce((sum, h) => sum + (h.batteryCapacityKwh || 0), 0);
  const totalSolarPanels = houses.reduce((sum, h) => sum + (h.solarPanelCount || 0), 0);

  const avgBatteryKwh = totalHouses > 0 ? totalBatteryKwh / totalHouses : 0;
  const avgPanels = totalHouses > 0 ? totalSolarPanels / totalHouses : 0;

  const topHouses = [...houses]
    .sort((a, b) => b.batteryCapacityKwh - a.batteryCapacityKwh)
    .slice(0, 5);

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <View style={styles.headerRow}>
        <View>
          <Text style={[styles.title, { color: colorScheme.onBackground }]}>
            Admin: System Stats
          </Text>
          <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
            Overall community & hardware overview
          </Text>
        </View>
        <TouchableOpacity
          onPress={onLogout}
          style={[styles.logoutButton, { borderColor: colorScheme.outline }]}
        >
          <Text style={[styles.logoutText, { color: colorScheme.error }]}>Log Out</Text>
        </TouchableOpacity>
      </View>

      <View style={styles.kpiGrid}>
        <View
          style={[
            styles.kpiCard,
            { backgroundColor: colorScheme.surfaceVariant, borderColor: colorScheme.outline },
          ]}
        >
          <Text style={[styles.kpiValue, { color: colorScheme.primary }]}>{totalUsers}</Text>
          <Text style={[styles.kpiLabel, { color: colorScheme.secondary }]}>Total Users</Text>
        </View>
        <View
          style={[
            styles.kpiCard,
            { backgroundColor: colorScheme.surfaceVariant, borderColor: colorScheme.outline },
          ]}
        >
          <Text style={[styles.kpiValue, { color: colorScheme.primary }]}>{totalHouses}</Text>
          <Text style={[styles.kpiLabel, { color: colorScheme.secondary }]}>Total Houses</Text>
        </View>
        <View
          style={[
            styles.kpiCard,
            { backgroundColor: colorScheme.surfaceVariant, borderColor: colorScheme.outline },
          ]}
        >
          <Text style={[styles.kpiValue, { color: colorScheme.primary }]}>
            {totalBatteryKwh.toFixed(1)} kWh
          </Text>
          <Text style={[styles.kpiLabel, { color: colorScheme.secondary }]}>
            Total Storage
          </Text>
        </View>
        <View
          style={[
            styles.kpiCard,
            { backgroundColor: colorScheme.surfaceVariant, borderColor: colorScheme.outline },
          ]}
        >
          <Text style={[styles.kpiValue, { color: colorScheme.primary }]}>
            {totalSolarPanels}
          </Text>
          <Text style={[styles.kpiLabel, { color: colorScheme.secondary }]}>Solar Panels</Text>
        </View>
      </View>

      <View
        style={[
          styles.card,
          { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
        ]}
      >
        <View style={styles.cardHeader}>
          <Text style={[styles.cardTitle, { color: colorScheme.onSurface }]}>
            Community Breakdown
          </Text>
          <TouchableOpacity onPress={onRefresh}>
            <Text style={{ color: colorScheme.primary, fontWeight: '600', fontSize: 13 }}>
              Refresh
            </Text>
          </TouchableOpacity>
        </View>

        <View style={styles.statRow}>
          <Text style={[styles.statLabel, { color: colorScheme.secondary }]}>Members</Text>
          <Text style={[styles.statValue, { color: colorScheme.onSurface }]}>
            {memberCount}
          </Text>
        </View>
        <View style={styles.statRow}>
          <Text style={[styles.statLabel, { color: colorScheme.secondary }]}>Admins</Text>
          <Text style={[styles.statValue, { color: colorScheme.onSurface }]}>
            {adminCount}
          </Text>
        </View>
        <View style={styles.statRow}>
          <Text style={[styles.statLabel, { color: colorScheme.secondary }]}>
            Avg Battery / House
          </Text>
          <Text style={[styles.statValue, { color: colorScheme.onSurface }]}>
            {avgBatteryKwh.toFixed(1)} kWh
          </Text>
        </View>
        <View style={styles.statRow}>
          <Text style={[styles.statLabel, { color: colorScheme.secondary }]}>
            Avg Panels / House
          </Text>
          <Text style={[styles.statValue, { color: colorScheme.onSurface }]}>
            {avgPanels.toFixed(1)}
          </Text>
        </View>
      </View>

      <View
        style={[
          styles.card,
          { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
        ]}
      >
        <Text style={[styles.cardTitle, { color: colorScheme.onSurface }]}>
          Top Houses by Storage
        </Text>
        {topHouses.length === 0 ? (
          <Text style={{ color: colorScheme.secondary, fontSize: 13 }}>
            No houses registered yet.
          </Text>
        ) : (
          topHouses.map((h) => (
            <View key={h.houseId} style={styles.statRow}>
              <Text style={[styles.statLabel, { color: colorScheme.onSurface }]}>
                {h.name || `House #${h.houseId}`}
              </Text>
              <Text style={[styles.statValue, { color: colorScheme.primary }]}>
                {h.batteryCapacityKwh} kWh • {h.solarPanelCount} panels
              </Text>
            </View>
          ))
        )}
      </View>
    </ScrollView>
  );
};

const styles = StyleSheet.create({
  container: { flex: 1 },
  content: { paddingHorizontal: 16, paddingTop: 44, paddingBottom: 32, gap: 14 },
  headerRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  title: { fontSize: 22, fontWeight: '700' },
  subtitle: { fontSize: 13, marginTop: 2 },
  logoutButton: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 12,
    paddingVertical: 6,
  },
  logoutText: { fontWeight: '600', fontSize: 13 },
  kpiGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },
  kpiCard: {
    width: '48%',
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
    gap: 4,
  },
  kpiValue: { fontSize: 22, fontWeight: '700' },
  kpiLabel: { fontSize: 12, fontWeight: '600' },
  card: {
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
    gap: 10,
  },
  cardHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  cardTitle: { fontSize: 16, fontWeight: '700' },
  statRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  statLabel: { fontSize: 14 },
  statValue: { fontSize: 14, fontWeight: '700' },
});

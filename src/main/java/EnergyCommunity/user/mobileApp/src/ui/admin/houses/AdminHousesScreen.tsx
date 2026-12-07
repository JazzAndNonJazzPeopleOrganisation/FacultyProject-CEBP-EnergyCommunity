import React, { useState } from 'react';
import {
  ActivityIndicator,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';
import { User } from '../../../domain/model/Models';
import { useAppTheme } from '../../theme/ThemeContext';
import { AdminHousesUiState } from './AdminHousesViewModel';

export interface AdminHousesScreenProps {
  state: AdminHousesUiState;
  users?: User[];
  onRefresh: () => void;
  onCreateHouse: (
    name: string,
    address: string,
    ownerId: string,
    latitude: number,
    longitude: number,
  ) => void;
  onDeleteHouse: (houseId: string) => void;
  onToggleSimulation?: () => void;
  onLogout: () => void;
}

export const AdminHousesScreen: React.FC<AdminHousesScreenProps> = ({
  state,
  users = [],
  onRefresh,
  onCreateHouse,
  onDeleteHouse,
  onLogout,
}) => {
  const { colorScheme } = useAppTheme();
  const [showForm, setShowForm] = useState(false);
  const [editingHouseId, setEditingHouseId] = useState<string | null>(null);
  const [name, setName] = useState('');
  const [address, setAddress] = useState('');
  const [ownerId, setOwnerId] = useState('1');
  const [isGeocoding, setIsGeocoding] = useState(false);

  const resetForm = () => {
    setName('');
    setAddress('');
    setOwnerId(users[0]?.id ?? '1');
    setEditingHouseId(null);
    setShowForm(false);
  };

  const geocodeAddress = async (addr: string): Promise<{ lat: number; lon: number }> => {
    try {
      const url = `https://nominatim.openstreetmap.org/search?format=json&limit=1&q=${encodeURIComponent(addr)}`;
      const res = await fetch(url, {
        headers: { 'User-Agent': 'EnergyCommunityMobileApp/1.0' },
      });
      const data = (await res.json()) as Array<{ lat: string; lon: string }>;
      if (data.length > 0) {
        const parsedLat = Number.parseFloat(data[0].lat);
        const parsedLon = Number.parseFloat(data[0].lon);
        if (!Number.isNaN(parsedLat) && !Number.isNaN(parsedLon)) {
          return { lat: parsedLat, lon: parsedLon };
        }
      }
    } catch {
      // Fallback to default coordinates when offline or geocoding fails
    }
    return { lat: 45.7489, lon: 21.2087 };
  };

  const handleSave = async () => {
    if (!name.trim() || !address.trim()) return;
    setIsGeocoding(true);
    const coords = await geocodeAddress(address.trim());
    setIsGeocoding(false);
    if (editingHouseId != null) {
      onDeleteHouse(editingHouseId);
    }
    onCreateHouse(name.trim(), address.trim(), ownerId.trim() || '1', coords.lat, coords.lon);
    resetForm();
  };

  const getOwnerLabel = (id: string) => {
    const found = users.find((u) => u.id === id);
    return found ? `${found.name} (#${id})` : `Owner #${id}`;
  };

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <View style={styles.headerRow}>
        <View>
          <Text style={[styles.title, { color: colorScheme.onBackground }]}>
            Admin: Houses
          </Text>
          <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
            Manage community houses & owners
          </Text>
        </View>
        <TouchableOpacity
          onPress={onLogout}
          style={[styles.logoutButton, { borderColor: colorScheme.outline }]}
        >
          <Text style={[styles.logoutText, { color: colorScheme.error }]}>Log Out</Text>
        </TouchableOpacity>
      </View>

      {state.error ? (
        <View style={[styles.errorBanner, { backgroundColor: colorScheme.surfaceVariant }]}>
          <Text style={{ color: colorScheme.error }}>{state.error}</Text>
        </View>
      ) : null}

      <View style={styles.listHeader}>
        <Text style={[styles.sectionTitle, { color: colorScheme.onBackground }]}>
          Registered Houses ({state.houses.length})
        </Text>
        <TouchableOpacity onPress={onRefresh}>
          <Text style={{ color: colorScheme.primary, fontWeight: '600' }}>Refresh</Text>
        </TouchableOpacity>
      </View>

      {state.isLoading ? (
        <ActivityIndicator color={colorScheme.primary} style={styles.loader} />
      ) : (
        state.houses.map((h) => (
          <View
            key={h.houseId}
            style={[
              styles.houseCard,
              { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
            ]}
          >
            <View style={styles.houseHeader}>
              <Text style={[styles.houseName, { color: colorScheme.onSurface }]}>
                {h.name || `House #${h.houseId}`}
              </Text>
              <View style={styles.rowActions}>
                <TouchableOpacity
                  onPress={() => {
                    setEditingHouseId(h.houseId);
                    setName(h.name || '');
                    setAddress(h.address || '');
                    setOwnerId(h.ownerId || '1');
                    setShowForm(true);
                  }}
                  style={[styles.editButton, { borderColor: colorScheme.primary }]}
                >
                  <Text style={{ color: colorScheme.primary, fontSize: 12, fontWeight: '600' }}>
                    Edit
                  </Text>
                </TouchableOpacity>
                <TouchableOpacity
                  onPress={() => onDeleteHouse(h.houseId)}
                  style={[styles.deleteButton, { borderColor: colorScheme.error }]}
                >
                  <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                    Delete
                  </Text>
                </TouchableOpacity>
              </View>
            </View>

            <Text style={[styles.houseAddress, { color: colorScheme.secondary }]}>
              {h.address || 'No address'}
            </Text>

            <View style={styles.metaRow}>
              <View style={[styles.metaPill, { backgroundColor: colorScheme.surfaceVariant }]}>
                <Text style={[styles.metaPillText, { color: colorScheme.onSurface }]}>
                  {getOwnerLabel(h.ownerId)}
                </Text>
              </View>
              <View style={[styles.metaPill, { backgroundColor: colorScheme.surfaceVariant }]}>
                <Text style={[styles.metaPillText, { color: colorScheme.onSurface }]}>
                  {h.batteryCapacityKwh} kWh Battery
                </Text>
              </View>
              <View style={[styles.metaPill, { backgroundColor: colorScheme.surfaceVariant }]}>
                <Text style={[styles.metaPillText, { color: colorScheme.onSurface }]}>
                  {h.solarPanelCount} Panels
                </Text>
              </View>
            </View>
          </View>
        ))
      )}

      {showForm ? (
        <View
          style={[
            styles.card,
            { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
          ]}
        >
          <Text style={[styles.cardTitle, { color: colorScheme.onSurface }]}>
            {editingHouseId != null ? 'Edit House' : 'Add New House'}
          </Text>
          <TextInput
            value={name}
            onChangeText={setName}
            placeholder="House name (e.g. Solar House)"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              { color: colorScheme.onSurface, borderColor: colorScheme.outline },
            ]}
          />
          <TextInput
            value={address}
            onChangeText={setAddress}
            placeholder="Address (e.g. 12 Oak Street)"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              { color: colorScheme.onSurface, borderColor: colorScheme.outline },
            ]}
          />

          {users.length > 0 ? (
            <View style={styles.assignBox}>
              <Text style={[styles.assignLabel, { color: colorScheme.secondary }]}>
                Assign to User
              </Text>
              <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.userChips}>
                {users.map((u) => {
                  const selected = ownerId === u.id;
                  return (
                    <TouchableOpacity
                      key={u.id}
                      onPress={() => setOwnerId(u.id)}
                      style={[
                        styles.userChip,
                        {
                          backgroundColor: selected
                            ? colorScheme.primary
                            : colorScheme.surfaceVariant,
                          borderColor: selected ? colorScheme.primary : colorScheme.outline,
                        },
                      ]}
                    >
                      <Text
                        style={{
                          color: selected ? colorScheme.onPrimary : colorScheme.onSurface,
                          fontSize: 12,
                          fontWeight: '600',
                        }}
                      >
                        {u.name} (#{u.id})
                      </Text>
                    </TouchableOpacity>
                  );
                })}
              </ScrollView>
            </View>
          ) : (
            <TextInput
              value={ownerId}
              onChangeText={setOwnerId}
              placeholder="Owner ID"
              placeholderTextColor={colorScheme.outline}
              keyboardType="numeric"
              style={[
                styles.input,
                { color: colorScheme.onSurface, borderColor: colorScheme.outline },
              ]}
            />
          )}

          <View style={styles.formActions}>
            <TouchableOpacity
              onPress={resetForm}
              style={[styles.cancelButton, { borderColor: colorScheme.outline }]}
            >
              <Text style={{ color: colorScheme.onSurface, fontWeight: '600' }}>Cancel</Text>
            </TouchableOpacity>
            <TouchableOpacity
              onPress={handleSave}
              disabled={state.isSubmitting || isGeocoding || !name.trim() || !address.trim()}
              style={[
                styles.primaryButton,
                {
                  flex: 1,
                  backgroundColor:
                    state.isSubmitting || isGeocoding || !name.trim() || !address.trim()
                      ? colorScheme.surfaceVariant
                      : colorScheme.primary,
                },
              ]}
            >
              <Text
                style={[
                  styles.primaryButtonText,
                  {
                    color:
                      state.isSubmitting || isGeocoding || !name.trim() || !address.trim()
                        ? colorScheme.outline
                        : colorScheme.onPrimary,
                  },
                ]}
              >
                {state.isSubmitting || isGeocoding
                  ? 'Saving...'
                  : editingHouseId != null
                    ? 'Update House'
                    : 'Create House'}
              </Text>
            </TouchableOpacity>
          </View>
        </View>
      ) : (
        <TouchableOpacity
          onPress={() => setShowForm(true)}
          style={[styles.primaryButton, { backgroundColor: colorScheme.primary }]}
        >
          <Text style={[styles.primaryButtonText, { color: colorScheme.onPrimary }]}>
            Add House
          </Text>
        </TouchableOpacity>
      )}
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
  errorBanner: { padding: 12, borderRadius: 10 },
  card: { borderWidth: 1, borderRadius: 14, padding: 14, gap: 10 },
  cardTitle: { fontSize: 16, fontWeight: '700' },
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
  },
  assignBox: { gap: 6 },
  assignLabel: { fontSize: 12, fontWeight: '600' },
  userChips: { gap: 8 },
  userChip: {
    borderWidth: 1,
    borderRadius: 20,
    paddingHorizontal: 12,
    paddingVertical: 6,
  },
  rowInputs: { flexDirection: 'row', gap: 8 },
  halfInput: { flex: 1 },
  formActions: { flexDirection: 'row', gap: 8 },
  cancelButton: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 10,
    paddingVertical: 12,
    alignItems: 'center',
  },
  primaryButton: { borderRadius: 10, paddingVertical: 12, alignItems: 'center' },
  primaryButtonText: { fontSize: 14, fontWeight: '700' },
  listHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  sectionTitle: { fontSize: 16, fontWeight: '700' },
  loader: { marginVertical: 20 },
  houseCard: {
    borderWidth: 1,
    borderRadius: 14,
    padding: 14,
    gap: 8,
  },
  houseHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: 8,
  },
  houseName: { fontSize: 16, fontWeight: '700', flex: 1 },
  houseAddress: { fontSize: 13 },
  metaRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  metaPill: { borderRadius: 8, paddingHorizontal: 8, paddingVertical: 4 },
  metaPillText: { fontSize: 11, fontWeight: '600' },
  rowActions: { flexDirection: 'row', gap: 6 },
  editButton: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  deleteButton: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
});

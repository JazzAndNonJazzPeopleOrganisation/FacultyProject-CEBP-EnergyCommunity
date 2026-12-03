import React, { useState } from 'react';
import {
  ActivityIndicator,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
  useColorScheme,
} from 'react-native';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';
import { AdminHousesUiState } from './AdminHousesViewModel';

export interface AdminHousesScreenProps {
  state: AdminHousesUiState;
  onRefresh: () => void;
  onCreateHouse: (
    name: string,
    address: string,
    ownerId: string,
    latitude: number,
    longitude: number,
  ) => void;
  onDeleteHouse: (houseId: string) => void;
  onToggleSimulation: () => void;
  onLogout: () => void;
}

export const AdminHousesScreen: React.FC<AdminHousesScreenProps> = ({
  state,
  onRefresh,
  onCreateHouse,
  onDeleteHouse,
  onToggleSimulation,
  onLogout,
}) => {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;
  const [name, setName] = useState('');
  const [address, setAddress] = useState('');
  const [ownerId, setOwnerId] = useState('1');
  const [lat, setLat] = useState('45.7489');
  const [lon, setLon] = useState('21.2087');

  const handleCreate = () => {
    if (!name.trim() || !address.trim()) return;
    const parsedLat = Number.parseFloat(lat) || 45.7489;
    const parsedLon = Number.parseFloat(lon) || 21.2087;
    onCreateHouse(name, address, ownerId, parsedLat, parsedLon);
    setName('');
    setAddress('');
  };

  const simRunning = state.simulation?.running ?? false;

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <View style={styles.headerRow}>
        <View>
          <Text style={[styles.title, { color: colorScheme.onBackground }]}>
            Admin: Case & Simulare
          </Text>
          <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
            Configurare case si motor telemetrie
          </Text>
        </View>
        <TouchableOpacity
          onPress={onLogout}
          style={[styles.logoutButton, { borderColor: colorScheme.outline }]}
        >
          <Text style={[styles.logoutText, { color: colorScheme.error }]}>Iesire</Text>
        </TouchableOpacity>
      </View>

      {state.error ? (
        <View style={[styles.errorBanner, { backgroundColor: colorScheme.surfaceVariant }]}>
          <Text style={{ color: colorScheme.error }}>{state.error}</Text>
        </View>
      ) : null}

      <View
        style={[
          styles.card,
          { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
        ]}
      >
        <View style={styles.simHeader}>
          <Text style={[styles.cardTitle, { color: colorScheme.onSurface }]}>
            Simulare Telemetrie
          </Text>
          <View
            style={[
              styles.statusPill,
              {
                backgroundColor: simRunning ? colorScheme.primary : colorScheme.surfaceVariant,
              },
            ]}
          >
            <Text
              style={{
                color: simRunning ? colorScheme.onPrimary : colorScheme.secondary,
                fontSize: 11,
                fontWeight: '700',
              }}
            >
              {simRunning ? 'PORNITA' : 'OPRITA'}
            </Text>
          </View>
        </View>
        <Text style={[styles.simDesc, { color: colorScheme.secondary }]}>
          Controleaza generatorul de date telemetrice (consum, productie solara, nivel baterie) pentru toate casele.
        </Text>
        <TouchableOpacity
          onPress={onToggleSimulation}
          disabled={state.isSubmitting}
          style={[
            styles.primaryButton,
            {
              backgroundColor: simRunning ? colorScheme.error : colorScheme.primary,
            },
          ]}
        >
          <Text style={[styles.primaryButtonText, { color: colorScheme.onPrimary }]}>
            {simRunning ? 'Opreste simularea' : 'Porneste simularea (5s)'}
          </Text>
        </TouchableOpacity>
      </View>

      <View
        style={[
          styles.card,
          { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
        ]}
      >
        <Text style={[styles.cardTitle, { color: colorScheme.onSurface }]}>
          Adauga casa noua
        </Text>
        <TextInput
          value={name}
          onChangeText={setName}
          placeholder="Nume casa (ex: Casa Solar Timisoara)"
          placeholderTextColor={colorScheme.outline}
          style={[
            styles.input,
            { color: colorScheme.onSurface, borderColor: colorScheme.outline },
          ]}
        />
        <TextInput
          value={address}
          onChangeText={setAddress}
          placeholder="Adresa (ex: Str. Lalelelor 12)"
          placeholderTextColor={colorScheme.outline}
          style={[
            styles.input,
            { color: colorScheme.onSurface, borderColor: colorScheme.outline },
          ]}
        />
        <View style={styles.rowInputs}>
          <TextInput
            value={ownerId}
            onChangeText={setOwnerId}
            placeholder="Owner ID"
            placeholderTextColor={colorScheme.outline}
            keyboardType="numeric"
            style={[
              styles.input,
              styles.halfInput,
              { color: colorScheme.onSurface, borderColor: colorScheme.outline },
            ]}
          />
          <TextInput
            value={lat}
            onChangeText={setLat}
            placeholder="Latitudine"
            placeholderTextColor={colorScheme.outline}
            keyboardType="numeric"
            style={[
              styles.input,
              styles.halfInput,
              { color: colorScheme.onSurface, borderColor: colorScheme.outline },
            ]}
          />
          <TextInput
            value={lon}
            onChangeText={setLon}
            placeholder="Longitudine"
            placeholderTextColor={colorScheme.outline}
            keyboardType="numeric"
            style={[
              styles.input,
              styles.halfInput,
              { color: colorScheme.onSurface, borderColor: colorScheme.outline },
            ]}
          />
        </View>
        <TouchableOpacity
          onPress={handleCreate}
          disabled={state.isSubmitting || !name.trim() || !address.trim()}
          style={[
            styles.primaryButton,
            {
              backgroundColor:
                state.isSubmitting || !name.trim() || !address.trim()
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
                  state.isSubmitting || !name.trim() || !address.trim()
                    ? colorScheme.outline
                    : colorScheme.onPrimary,
              },
            ]}
          >
            {state.isSubmitting ? 'Se salveaza...' : 'Creeaza casa'}
          </Text>
        </TouchableOpacity>
      </View>

      <View style={styles.listHeader}>
        <Text style={[styles.sectionTitle, { color: colorScheme.onBackground }]}>
          Case inregistrate ({state.houses.length})
        </Text>
        <TouchableOpacity onPress={onRefresh}>
          <Text style={{ color: colorScheme.primary, fontWeight: '600' }}>Reincarca</Text>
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
            <View style={styles.houseInfo}>
              <Text style={[styles.houseName, { color: colorScheme.onSurface }]}>
                {h.name || `Casa #${h.houseId}`}
              </Text>
              <Text style={[styles.houseMeta, { color: colorScheme.secondary }]}>
                {h.address || 'Fara adresa'} • Owner #{h.ownerId}
              </Text>
              <Text style={[styles.houseMeta, { color: colorScheme.secondary }]}>
                GPS: {h.location.latitude.toFixed(4)}, {h.location.longitude.toFixed(4)} •{' '}
                {h.batteryCapacityKwh} kWh • {h.solarPanelCount} panouri
              </Text>
            </View>
            <TouchableOpacity
              onPress={() => onDeleteHouse(h.houseId)}
              style={[styles.deleteButton, { borderColor: colorScheme.error }]}
            >
              <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                Sterge
              </Text>
            </TouchableOpacity>
          </View>
        ))
      )}
    </ScrollView>
  );
};

const styles = StyleSheet.create({
  container: { flex: 1 },
  content: { padding: 16, gap: 14, paddingBottom: 32 },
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
  simHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  statusPill: { paddingHorizontal: 10, paddingVertical: 4, borderRadius: 999 },
  simDesc: { fontSize: 13, lineHeight: 18 },
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
  },
  rowInputs: { flexDirection: 'row', gap: 8 },
  halfInput: { flex: 1 },
  primaryButton: {
    borderRadius: 10,
    paddingVertical: 12,
    alignItems: 'center',
  },
  primaryButtonText: { fontWeight: '700', fontSize: 14 },
  listHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginTop: 4,
  },
  sectionTitle: { fontSize: 16, fontWeight: '700' },
  loader: { marginVertical: 20 },
  houseCard: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 12,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  houseInfo: { flex: 1, gap: 3 },
  houseName: { fontSize: 15, fontWeight: '700' },
  houseMeta: { fontSize: 12 },
  deleteButton: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 6,
    marginLeft: 8,
  },
});

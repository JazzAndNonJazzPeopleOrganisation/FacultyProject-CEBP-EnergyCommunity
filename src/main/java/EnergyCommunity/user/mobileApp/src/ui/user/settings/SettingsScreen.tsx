import React, { useState } from 'react';
import {
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
  useColorScheme,
} from 'react-native';
import { PanelOrientation, User } from '../../../domain/model/Models';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';
import { Typography } from '../../theme/Type';
import { SettingsUiState } from './SettingsViewModel';

export interface SettingsScreenProps {
  user: User;
  state: SettingsUiState;
  onAddBattery: (model: string, capacityKwh: number, maxPowerKw: number) => void;
  onDeleteBattery: (batteryId?: number) => void;
  onAddSolarPanel: (
    model: string,
    maxCapacityKw: number,
    orientation: PanelOrientation,
  ) => void;
  onDeleteSolarPanel: (panelId?: number) => void;
  onLogout: () => void;
}

export const SettingsScreen: React.FC<SettingsScreenProps> = ({
  user,
  state,
  onAddBattery,
  onDeleteBattery,
  onAddSolarPanel,
  onDeleteSolarPanel,
  onLogout,
}) => {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;

  const [batModel, setBatModel] = useState('Tesla Powerwall 3');
  const [batCapacity, setBatCapacity] = useState('13.5');
  const [batPower, setBatPower] = useState('5.0');

  const [panelModel, setPanelModel] = useState('SunPower Maxeon 6');
  const [panelCapacity, setPanelCapacity] = useState('6.5');

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <Text style={[Typography.titleLarge, { color: colorScheme.onBackground }]}>
        Profil & Hardware Locuinta
      </Text>

      {/* Card Profil Utilizator */}
      <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
        <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
          {user.name} ({user.role})
        </Text>
        <Text style={{ color: colorScheme.secondary, fontSize: 13 }}>
          Email: {user.email} | Casa ID: {user.houseId ?? 'N/A'}
        </Text>
        {state.config ? (
          <Text style={{ color: colorScheme.secondary, fontSize: 12 }}>
            Coordonate GPS Casa: {state.config.location.latitude.toFixed(4)},{' '}
            {state.config.location.longitude.toFixed(4)}
          </Text>
        ) : null}
      </View>

      {state.feedback ? (
        <Text style={[styles.feedbackText, { color: colorScheme.primary }]}>
          {state.feedback}
        </Text>
      ) : null}

      {state.error ? (
        <Text style={[styles.feedbackText, { color: colorScheme.error }]}>
          {state.error}
        </Text>
      ) : null}

      {/* Gestiune Baterii */}
      <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
        <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
          Baterii Instalate ({state.batteries.length})
        </Text>

        {state.batteries.map((b, idx) => (
          <View
            key={b.id ?? idx}
            style={[styles.unitRow, { backgroundColor: colorScheme.surface }]}
          >
            <View style={{ flex: 1 }}>
              <Text style={[styles.unitTitle, { color: colorScheme.onSurface }]}>
                {b.model}
              </Text>
              <Text style={[styles.unitSub, { color: colorScheme.secondary }]}>
                {b.capacityKwh} kWh • {b.currentChargePercentage}% • {b.status}
              </Text>
            </View>
            {b.id != null ? (
              <TouchableOpacity
                onPress={() => onDeleteBattery(b.id)}
                style={[styles.deleteBtn, { borderColor: colorScheme.error }]}
              >
                <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                  Sterge
                </Text>
              </TouchableOpacity>
            ) : null}
          </View>
        ))}

        <View style={styles.formRow}>
          <TextInput
            value={batModel}
            onChangeText={setBatModel}
            placeholder="Model baterie"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              {
                flex: 2,
                color: colorScheme.onSurface,
                borderColor: colorScheme.outline,
                backgroundColor: colorScheme.surface,
              },
            ]}
          />
          <TextInput
            value={batCapacity}
            onChangeText={setBatCapacity}
            placeholder="kWh"
            keyboardType="numeric"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              {
                flex: 1,
                color: colorScheme.onSurface,
                borderColor: colorScheme.outline,
                backgroundColor: colorScheme.surface,
              },
            ]}
          />
          <TextInput
            value={batPower}
            onChangeText={setBatPower}
            placeholder="kW"
            keyboardType="numeric"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              {
                flex: 1,
                color: colorScheme.onSurface,
                borderColor: colorScheme.outline,
                backgroundColor: colorScheme.surface,
              },
            ]}
          />
        </View>

        <TouchableOpacity
          onPress={() =>
            onAddBattery(batModel, Number(batCapacity) || 13.5, Number(batPower) || 5.0)
          }
          style={[styles.addBtn, { backgroundColor: colorScheme.primary }]}
        >
          <Text style={{ color: colorScheme.onPrimary, fontWeight: '600', fontSize: 13 }}>
            Adauga Baterie
          </Text>
        </TouchableOpacity>
      </View>

      {/* Gestiune Panouri Solare */}
      <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
        <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
          Panouri Solare Instalate ({state.solarPanels.length})
        </Text>

        {state.solarPanels.map((p, idx) => (
          <View
            key={p.id ?? idx}
            style={[styles.unitRow, { backgroundColor: colorScheme.surface }]}
          >
            <View style={{ flex: 1 }}>
              <Text style={[styles.unitTitle, { color: colorScheme.onSurface }]}>
                {p.model}
              </Text>
              <Text style={[styles.unitSub, { color: colorScheme.secondary }]}>
                {p.maxCapacityKw} kW • Randament {p.efficiency}% • {p.orientation}
              </Text>
            </View>
            {p.id != null ? (
              <TouchableOpacity
                onPress={() => onDeleteSolarPanel(p.id)}
                style={[styles.deleteBtn, { borderColor: colorScheme.error }]}
              >
                <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                  Sterge
                </Text>
              </TouchableOpacity>
            ) : null}
          </View>
        ))}

        <View style={styles.formRow}>
          <TextInput
            value={panelModel}
            onChangeText={setPanelModel}
            placeholder="Model panou solar"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              {
                flex: 2,
                color: colorScheme.onSurface,
                borderColor: colorScheme.outline,
                backgroundColor: colorScheme.surface,
              },
            ]}
          />
          <TextInput
            value={panelCapacity}
            onChangeText={setPanelCapacity}
            placeholder="kW"
            keyboardType="numeric"
            placeholderTextColor={colorScheme.outline}
            style={[
              styles.input,
              {
                flex: 1,
                color: colorScheme.onSurface,
                borderColor: colorScheme.outline,
                backgroundColor: colorScheme.surface,
              },
            ]}
          />
        </View>

        <TouchableOpacity
          onPress={() =>
            onAddSolarPanel(
              panelModel,
              Number(panelCapacity) || 6.5,
              PanelOrientation.SOUTH,
            )
          }
          style={[styles.addBtn, { backgroundColor: colorScheme.primary }]}
        >
          <Text style={{ color: colorScheme.onPrimary, fontWeight: '600', fontSize: 13 }}>
            Adauga Panou Solar
          </Text>
        </TouchableOpacity>
      </View>

      <TouchableOpacity
        onPress={onLogout}
        style={[styles.logoutBtn, { borderColor: colorScheme.error }]}
      >
        <Text style={{ color: colorScheme.error, fontWeight: '700' }}>
          Delogare ({user.email})
        </Text>
      </TouchableOpacity>
    </ScrollView>
  );
};

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  content: {
    padding: 16,
    gap: 14,
    paddingBottom: 28,
  },
  card: {
    padding: 14,
    borderRadius: 12,
    gap: 10,
  },
  feedbackText: {
    fontSize: 13,
    fontWeight: '600',
  },
  unitRow: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 10,
    borderRadius: 10,
    gap: 8,
  },
  unitTitle: {
    fontSize: 14,
    fontWeight: '700',
  },
  unitSub: {
    fontSize: 12,
  },
  deleteBtn: {
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 12,
    borderWidth: 1,
  },
  formRow: {
    flexDirection: 'row',
    gap: 8,
    marginTop: 4,
  },
  input: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 8,
    fontSize: 13,
  },
  addBtn: {
    paddingVertical: 10,
    borderRadius: 18,
    alignItems: 'center',
  },
  logoutBtn: {
    paddingVertical: 12,
    borderRadius: 18,
    borderWidth: 1,
    alignItems: 'center',
    marginTop: 6,
  },
});

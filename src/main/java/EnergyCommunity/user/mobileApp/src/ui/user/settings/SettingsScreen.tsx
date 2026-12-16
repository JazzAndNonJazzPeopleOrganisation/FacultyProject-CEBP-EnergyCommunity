import React, { useState } from 'react';
import {
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from 'react-native';
import { BatteryStatus, PanelOrientation, User } from '../../../domain/model/Models';
import { useAppTheme } from '../../theme/ThemeContext';
import { Typography } from '../../theme/Type';
import { SettingsUiState } from './SettingsViewModel';

export interface SettingsScreenProps {
  user: User;
  state: SettingsUiState;
  onAddBattery: (
    model: string,
    capacityKwh: number,
    maxPowerKw: number,
    currentChargePercentage?: number,
    status?: BatteryStatus,
  ) => void;
  onDeleteBattery: (batteryId?: number) => void;
  onAddSolarPanel: (
    model: string,
    maxCapacityKw: number,
    orientation: PanelOrientation,
    efficiency?: number,
  ) => void;
  onDeleteSolarPanel: (panelId?: number) => void;
  onLogout: () => void;
}

export const SettingsScreen: React.FC<SettingsScreenProps> = ({
  state,
  onAddBattery,
  onDeleteBattery,
  onAddSolarPanel,
  onDeleteSolarPanel,
}) => {
  const { colorScheme } = useAppTheme();

  const [showBatteryForm, setShowBatteryForm] = useState(false);
  const [editingBatteryId, setEditingBatteryId] = useState<number | null>(null);
  const [batModel, setBatModel] = useState('');
  const [batCapacity, setBatCapacity] = useState('');
  const [batPower, setBatPower] = useState('');
  const [batCharge, setBatCharge] = useState('');
  const [batStatus, setBatStatus] = useState<BatteryStatus>(BatteryStatus.IDLE);

  const [showPanelForm, setShowPanelForm] = useState(false);
  const [editingPanelId, setEditingPanelId] = useState<number | null>(null);
  const [panelModel, setPanelModel] = useState('');
  const [panelCapacity, setPanelCapacity] = useState('');
  const [panelEfficiency, setPanelEfficiency] = useState('');
  const [panelOrientation, setPanelOrientation] = useState<PanelOrientation>(PanelOrientation.SOUTH);

  const handleSaveBattery = () => {
    const model = batModel.trim() || 'Tesla Powerwall 3';
    if (editingBatteryId != null) {
      onDeleteBattery(editingBatteryId);
    }
    onAddBattery(
      model,
      Number(batCapacity) || 13.5,
      Number(batPower) || 5.0,
      batCharge.trim() !== '' ? Number(batCharge) : 50,
      batStatus,
    );
    setBatModel('');
    setBatCapacity('');
    setBatPower('');
    setBatCharge('');
    setBatStatus(BatteryStatus.IDLE);
    setEditingBatteryId(null);
    setShowBatteryForm(false);
  };

  const handleSavePanel = () => {
    const model = panelModel.trim() || 'SunPower Maxeon 6';
    if (editingPanelId != null) {
      onDeleteSolarPanel(editingPanelId);
    }
    onAddSolarPanel(
      model,
      Number(panelCapacity) || 6.5,
      panelOrientation,
      panelEfficiency.trim() !== '' ? Number(panelEfficiency) : 20.0,
    );
    setPanelModel('');
    setPanelCapacity('');
    setPanelEfficiency('');
    setPanelOrientation(PanelOrientation.SOUTH);
    setEditingPanelId(null);
    setShowPanelForm(false);
  };

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <Text style={[Typography.titleLarge, { color: colorScheme.onBackground }]}>
        Home Hardware
      </Text>

      {state.error ? (
        <Text style={[styles.feedbackText, { color: colorScheme.error }]}>
          {state.error}
        </Text>
      ) : null}

      {/* Batteries Section */}
      <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
        <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
          Installed Batteries ({state.batteries.length})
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
              <View style={styles.rowActions}>
                <TouchableOpacity
                  onPress={() => {
                    setEditingBatteryId(b.id!);
                    setBatModel(b.model);
                    setBatCapacity(String(b.capacityKwh));
                    setBatPower(String(b.maxPowerKw ?? 5.0));
                    setShowBatteryForm(true);
                  }}
                  style={[styles.updateBtn, { borderColor: colorScheme.primary }]}
                >
                  <Text style={{ color: colorScheme.primary, fontSize: 12, fontWeight: '600' }}>
                    Update
                  </Text>
                </TouchableOpacity>
                <TouchableOpacity
                  onPress={() => onDeleteBattery(b.id)}
                  style={[styles.deleteBtn, { borderColor: colorScheme.error }]}
                >
                  <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                    Delete
                  </Text>
                </TouchableOpacity>
              </View>
            ) : null}
          </View>
        ))}

        {showBatteryForm ? (
          <View style={styles.formBox}>
            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Model Name
              </Text>
              <TextInput
                value={batModel}
                onChangeText={setBatModel}
                placeholder="e.g. Tesla Powerwall 3"
                placeholderTextColor={colorScheme.outline}
                style={[
                  styles.input,
                  {
                    color: colorScheme.onSurface,
                    borderColor: colorScheme.outline,
                    backgroundColor: colorScheme.surface,
                  },
                ]}
              />
            </View>

            <View style={styles.formRow}>
              <View style={[styles.fieldGroup, { flex: 1 }]}>
                <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                  Capacity (kWh)
                </Text>
                <TextInput
                  value={batCapacity}
                  onChangeText={setBatCapacity}
                  placeholder="13.5"
                  keyboardType="numeric"
                  placeholderTextColor={colorScheme.outline}
                  style={[
                    styles.input,
                    {
                      color: colorScheme.onSurface,
                      borderColor: colorScheme.outline,
                      backgroundColor: colorScheme.surface,
                    },
                  ]}
                />
              </View>
              <View style={[styles.fieldGroup, { flex: 1 }]}>
                <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                  Max Power (kW)
                </Text>
                <TextInput
                  value={batPower}
                  onChangeText={setBatPower}
                  placeholder="5.0"
                  keyboardType="numeric"
                  placeholderTextColor={colorScheme.outline}
                  style={[
                    styles.input,
                    {
                      color: colorScheme.onSurface,
                      borderColor: colorScheme.outline,
                      backgroundColor: colorScheme.surface,
                    },
                  ]}
                />
              </View>
            </View>

            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Current Charge (%)
              </Text>
              <TextInput
                value={batCharge}
                onChangeText={setBatCharge}
                placeholder="50"
                keyboardType="numeric"
                placeholderTextColor={colorScheme.outline}
                style={[
                  styles.input,
                  {
                    color: colorScheme.onSurface,
                    borderColor: colorScheme.outline,
                    backgroundColor: colorScheme.surface,
                  },
                ]}
              />
            </View>

            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Status
              </Text>
              <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 6 }}>
                {Object.values(BatteryStatus).map((st) => {
                  const selected = batStatus === st;
                  return (
                    <TouchableOpacity
                      key={st}
                      onPress={() => setBatStatus(st)}
                      style={{
                        paddingHorizontal: 10,
                        paddingVertical: 6,
                        borderRadius: 12,
                        borderWidth: 1,
                        borderColor: selected ? colorScheme.primary : colorScheme.outline,
                        backgroundColor: selected ? colorScheme.primary : colorScheme.surface,
                      }}
                    >
                      <Text
                        style={{
                          fontSize: 12,
                          fontWeight: '600',
                          color: selected ? colorScheme.onPrimary : colorScheme.onSurface,
                        }}
                      >
                        {st}
                      </Text>
                    </TouchableOpacity>
                  );
                })}
              </View>
            </View>

            <View style={styles.formActions}>
              <TouchableOpacity
                onPress={() => {
                  setEditingBatteryId(null);
                  setShowBatteryForm(false);
                }}
                style={[styles.cancelBtn, { borderColor: colorScheme.outline }]}
              >
                <Text style={{ color: colorScheme.onSurface, fontWeight: '600', fontSize: 13 }}>
                  Cancel
                </Text>
              </TouchableOpacity>
              <TouchableOpacity
                onPress={handleSaveBattery}
                style={[styles.saveBtn, { backgroundColor: colorScheme.primary }]}
              >
                <Text style={{ color: colorScheme.onPrimary, fontWeight: '600', fontSize: 13 }}>
                  {editingBatteryId != null ? 'Update Battery' : 'Save Battery'}
                </Text>
              </TouchableOpacity>
            </View>
          </View>
        ) : (
          <TouchableOpacity
            onPress={() => setShowBatteryForm(true)}
            style={[styles.addBtn, { backgroundColor: colorScheme.primary }]}
          >
            <Text style={{ color: colorScheme.onPrimary, fontWeight: '600', fontSize: 13 }}>
              Add Battery
            </Text>
          </TouchableOpacity>
        )}
      </View>

      {/* Solar Panels Section */}
      <View style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}>
        <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
          Installed Solar Panels ({state.solarPanels.length})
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
                {p.maxCapacityKw} kW • Efficiency {p.efficiency}% • {p.orientation}
              </Text>
            </View>
            {p.id != null ? (
              <View style={styles.rowActions}>
                <TouchableOpacity
                  onPress={() => {
                    setEditingPanelId(p.id!);
                    setPanelModel(p.model);
                    setPanelCapacity(String(p.maxCapacityKw));
                    setPanelEfficiency(String(p.efficiency));
                    setPanelOrientation(p.orientation);
                    setShowPanelForm(true);
                  }}
                  style={[styles.updateBtn, { borderColor: colorScheme.primary }]}
                >
                  <Text style={{ color: colorScheme.primary, fontSize: 12, fontWeight: '600' }}>
                    Update
                  </Text>
                </TouchableOpacity>
                <TouchableOpacity
                  onPress={() => onDeleteSolarPanel(p.id)}
                  style={[styles.deleteBtn, { borderColor: colorScheme.error }]}
                >
                  <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                    Delete
                  </Text>
                </TouchableOpacity>
              </View>
            ) : null}
          </View>
        ))}

        {showPanelForm ? (
          <View style={styles.formBox}>
            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Model Name
              </Text>
              <TextInput
                value={panelModel}
                onChangeText={setPanelModel}
                placeholder="e.g. SunPower Maxeon 6"
                placeholderTextColor={colorScheme.outline}
                style={[
                  styles.input,
                  {
                    color: colorScheme.onSurface,
                    borderColor: colorScheme.outline,
                    backgroundColor: colorScheme.surface,
                  },
                ]}
              />
            </View>

            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Max Capacity (kW)
              </Text>
              <TextInput
                value={panelCapacity}
                onChangeText={setPanelCapacity}
                placeholder="6.5"
                keyboardType="numeric"
                placeholderTextColor={colorScheme.outline}
                style={[
                  styles.input,
                  {
                    color: colorScheme.onSurface,
                    borderColor: colorScheme.outline,
                    backgroundColor: colorScheme.surface,
                  },
                ]}
              />
            </View>

            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Efficiency (%)
              </Text>
              <TextInput
                value={panelEfficiency}
                onChangeText={setPanelEfficiency}
                placeholder="22.8"
                keyboardType="numeric"
                placeholderTextColor={colorScheme.outline}
                style={[
                  styles.input,
                  {
                    color: colorScheme.onSurface,
                    borderColor: colorScheme.outline,
                    backgroundColor: colorScheme.surface,
                  },
                ]}
              />
            </View>

            <View style={styles.fieldGroup}>
              <Text style={[styles.fieldLabel, { color: colorScheme.secondary }]}>
                Orientation
              </Text>
              <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: 6 }}>
                {Object.values(PanelOrientation).map((ori) => {
                  const selected = panelOrientation === ori;
                  return (
                    <TouchableOpacity
                      key={ori}
                      onPress={() => setPanelOrientation(ori)}
                      style={{
                        paddingHorizontal: 10,
                        paddingVertical: 6,
                        borderRadius: 12,
                        borderWidth: 1,
                        borderColor: selected ? colorScheme.primary : colorScheme.outline,
                        backgroundColor: selected ? colorScheme.primary : colorScheme.surface,
                      }}
                    >
                      <Text
                        style={{
                          fontSize: 12,
                          fontWeight: '600',
                          color: selected ? colorScheme.onPrimary : colorScheme.onSurface,
                        }}
                      >
                        {ori}
                      </Text>
                    </TouchableOpacity>
                  );
                })}
              </View>
            </View>

            <View style={styles.formActions}>
              <TouchableOpacity
                onPress={() => {
                  setEditingPanelId(null);
                  setShowPanelForm(false);
                }}
                style={[styles.cancelBtn, { borderColor: colorScheme.outline }]}
              >
                <Text style={{ color: colorScheme.onSurface, fontWeight: '600', fontSize: 13 }}>
                  Cancel
                </Text>
              </TouchableOpacity>
              <TouchableOpacity
                onPress={handleSavePanel}
                style={[styles.saveBtn, { backgroundColor: colorScheme.primary }]}
              >
                <Text style={{ color: colorScheme.onPrimary, fontWeight: '600', fontSize: 13 }}>
                  {editingPanelId != null ? 'Update Panel' : 'Save Solar Panel'}
                </Text>
              </TouchableOpacity>
            </View>
          </View>
        ) : (
          <TouchableOpacity
            onPress={() => setShowPanelForm(true)}
            style={[styles.addBtn, { backgroundColor: colorScheme.primary }]}
          >
            <Text style={{ color: colorScheme.onPrimary, fontWeight: '600', fontSize: 13 }}>
              Add Solar Panel
            </Text>
          </TouchableOpacity>
        )}
      </View>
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
    paddingBottom: 24,
    gap: 14,
  },
  feedbackText: {
    fontSize: 13,
    fontWeight: '600',
  },
  card: {
    padding: 14,
    borderRadius: 16,
    gap: 10,
  },
  unitRow: {
    flexDirection: 'row',
    alignItems: 'center',
    padding: 10,
    borderRadius: 12,
    gap: 10,
  },
  unitTitle: {
    fontSize: 14,
    fontWeight: '700',
  },
  unitSub: {
    fontSize: 12,
    marginTop: 2,
  },
  rowActions: {
    flexDirection: 'row',
    gap: 6,
  },
  updateBtn: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  deleteBtn: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  formBox: {
    gap: 10,
    marginTop: 4,
  },
  fieldGroup: {
    gap: 4,
  },
  fieldLabel: {
    fontSize: 12,
    fontWeight: '600',
  },
  formRow: {
    flexDirection: 'row',
    gap: 8,
  },
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 10,
    paddingVertical: 8,
    fontSize: 13,
  },
  formActions: {
    flexDirection: 'row',
    gap: 8,
  },
  cancelBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 12,
    paddingVertical: 10,
    alignItems: 'center',
  },
  saveBtn: {
    flex: 1,
    borderRadius: 12,
    paddingVertical: 10,
    alignItems: 'center',
  },
  addBtn: {
    borderRadius: 12,
    paddingVertical: 10,
    alignItems: 'center',
  },
});

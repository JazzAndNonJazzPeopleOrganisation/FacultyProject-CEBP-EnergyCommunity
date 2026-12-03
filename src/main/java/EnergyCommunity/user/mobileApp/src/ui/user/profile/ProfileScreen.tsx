import React, { useState } from 'react';
import { StyleSheet, Switch, Text, TextInput, TouchableOpacity, View } from 'react-native';
import { User } from '../../../domain/model/Models';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';

export interface ProfileScreenProps {
  user: User;
  isDark: boolean;
  onToggleTheme: () => void;
  onLogout: () => void;
}

export const ProfileScreen: React.FC<ProfileScreenProps> = ({
  user,
  isDark,
  onToggleTheme,
  onLogout,
}) => {
  const colorScheme = isDark ? DarkColorScheme : LightColorScheme;
  const [houseName, setHouseName] = useState(
    user.houseId ? `House #${user.houseId}` : 'My House',
  );
  const [editingHouse, setEditingHouse] = useState(false);
  const [draftHouseName, setDraftHouseName] = useState(houseName);

  return (
    <View style={[styles.container, { backgroundColor: colorScheme.background }]}>
      <Text style={[styles.title, { color: colorScheme.onBackground }]}>Profile</Text>

      <View
        style={[
          styles.card,
          styles.profileCard,
          { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
        ]}
      >
        <View style={[styles.avatar, { backgroundColor: colorScheme.primary }]}>
          <Text style={[styles.avatarText, { color: colorScheme.onPrimary }]}>
            {user.name
              .split(' ')
              .map((p) => p[0])
              .join('')
              .slice(0, 2)
              .toUpperCase()}
          </Text>
        </View>
        <Text style={[styles.name, { color: colorScheme.onSurface }]}>{user.name}</Text>
        <Text style={[styles.meta, { color: colorScheme.secondary }]}>{user.email}</Text>
        {user.houseId ? (
          editingHouse ? (
            <View style={styles.editHouseBox}>
              <TextInput
                value={draftHouseName}
                onChangeText={setDraftHouseName}
                placeholder="House name"
                placeholderTextColor={colorScheme.outline}
                style={[
                  styles.houseInput,
                  { color: colorScheme.onSurface, borderColor: colorScheme.outline },
                ]}
              />
              <View style={styles.editHouseActions}>
                <TouchableOpacity
                  onPress={() => {
                    setDraftHouseName(houseName);
                    setEditingHouse(false);
                  }}
                  style={[styles.smallBtn, { borderColor: colorScheme.outline }]}
                >
                  <Text style={{ color: colorScheme.onSurface, fontSize: 13, fontWeight: '600' }}>
                    Cancel
                  </Text>
                </TouchableOpacity>
                <TouchableOpacity
                  onPress={() => {
                    if (draftHouseName.trim()) {
                      setHouseName(draftHouseName.trim());
                    }
                    setEditingHouse(false);
                  }}
                  style={[styles.smallBtn, { backgroundColor: colorScheme.primary, borderColor: colorScheme.primary }]}
                >
                  <Text style={{ color: colorScheme.onPrimary, fontSize: 13, fontWeight: '600' }}>
                    Save
                  </Text>
                </TouchableOpacity>
              </View>
            </View>
          ) : (
            <View style={styles.houseRow}>
              <Text style={[styles.meta, { color: colorScheme.secondary }]}>
                {houseName}
              </Text>
              <TouchableOpacity
                onPress={() => {
                  setDraftHouseName(houseName);
                  setEditingHouse(true);
                }}
                style={[styles.editBtn, { borderColor: colorScheme.primary }]}
              >
                <Text style={{ color: colorScheme.primary, fontSize: 12, fontWeight: '600' }}>
                  Edit
                </Text>
              </TouchableOpacity>
            </View>
          )
        ) : null}
      </View>

      <View
        style={[
          styles.card,
          styles.row,
          { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
        ]}
      >
        <View>
          <Text style={[styles.rowTitle, { color: colorScheme.onSurface }]}>
            Dark Mode
          </Text>
          <Text style={[styles.meta, { color: colorScheme.secondary }]}>
            {isDark ? 'Dark theme active' : 'Light theme active'}
          </Text>
        </View>
        <Switch
          value={isDark}
          onValueChange={onToggleTheme}
          trackColor={{ false: colorScheme.outline, true: colorScheme.primary }}
          thumbColor={colorScheme.onPrimary}
        />
      </View>

      <TouchableOpacity
        style={[styles.logoutButton, { backgroundColor: colorScheme.error }]}
        onPress={onLogout}
      >
        <Text style={styles.logoutText}>Log Out</Text>
      </TouchableOpacity>
    </View>
  );
};

const styles = StyleSheet.create({
  container: {
    flex: 1,
    paddingHorizontal: 20,
    paddingTop: 44,
    paddingBottom: 20,
    gap: 16,
  },
  title: {
    fontSize: 24,
    fontWeight: '700',
  },
  card: {
    borderWidth: 1,
    borderRadius: 22,
    padding: 20,
    gap: 8,
    shadowColor: '#000',
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.06,
    shadowRadius: 12,
    elevation: 2,
  },
  profileCard: {
    alignItems: 'center',
    paddingVertical: 24,
  },
  avatar: {
    width: 64,
    height: 64,
    borderRadius: 32,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 6,
  },
  avatarText: {
    fontSize: 22,
    fontWeight: '700',
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  name: {
    fontSize: 24,
    fontWeight: '700',
  },
  rowTitle: {
    fontSize: 16,
    fontWeight: '600',
  },
  meta: {
    fontSize: 15,
  },
  houseRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    width: '100%',
    gap: 12,
    marginTop: 8,
  },
  editBtn: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 14,
    paddingVertical: 6,
  },
  editHouseBox: {
    width: '100%',
    marginTop: 10,
    gap: 10,
  },
  houseInput: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 15,
  },
  editHouseActions: {
    flexDirection: 'row',
    gap: 10,
  },
  smallBtn: {
    flex: 1,
    borderWidth: 1,
    borderRadius: 12,
    paddingVertical: 11,
    paddingHorizontal: 12,
    alignItems: 'center',
  },
  logoutButton: {
    marginTop: 'auto',
    paddingVertical: 15,
    borderRadius: 999,
    alignItems: 'center',
  },
  logoutText: {
    color: '#FFFFFF',
    fontSize: 15,
    fontWeight: '700',
  },
});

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
import { UserRole } from '../../../domain/model/Models';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';
import { AdminUsersUiState } from './AdminUsersViewModel';

export interface AdminUsersScreenProps {
  state: AdminUsersUiState;
  onRefresh: () => void;
  onCreateUser: (name: string, email: string, phone?: string) => void;
  onDeleteUser: (userId: string) => void;
  onLogout: () => void;
}

export const AdminUsersScreen: React.FC<AdminUsersScreenProps> = ({
  state,
  onRefresh,
  onCreateUser,
  onDeleteUser,
  onLogout,
}) => {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');

  const handleCreate = () => {
    if (!name.trim() || !email.trim()) return;
    onCreateUser(name, email, phone);
    setName('');
    setEmail('');
    setPhone('');
  };

  return (
    <ScrollView
      style={[styles.container, { backgroundColor: colorScheme.background }]}
      contentContainerStyle={styles.content}
    >
      <View style={styles.headerRow}>
        <View>
          <Text style={[styles.title, { color: colorScheme.onBackground }]}>
            Admin: Utilizatori
          </Text>
          <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
            Gestionare membri comunitate energetica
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
        <Text style={[styles.cardTitle, { color: colorScheme.onSurface }]}>
          Adauga utilizator nou
        </Text>
        <TextInput
          value={name}
          onChangeText={setName}
          placeholder="Nume complet (ex: Ion Popescu)"
          placeholderTextColor={colorScheme.outline}
          style={[
            styles.input,
            { color: colorScheme.onSurface, borderColor: colorScheme.outline },
          ]}
        />
        <TextInput
          value={email}
          onChangeText={setEmail}
          placeholder="Email (ex: ion@energy.ro)"
          placeholderTextColor={colorScheme.outline}
          keyboardType="email-address"
          autoCapitalize="none"
          style={[
            styles.input,
            { color: colorScheme.onSurface, borderColor: colorScheme.outline },
          ]}
        />
        <TextInput
          value={phone}
          onChangeText={setPhone}
          placeholder="Telefon (optional)"
          placeholderTextColor={colorScheme.outline}
          keyboardType="phone-pad"
          style={[
            styles.input,
            { color: colorScheme.onSurface, borderColor: colorScheme.outline },
          ]}
        />
        <TouchableOpacity
          onPress={handleCreate}
          disabled={state.isSubmitting || !name.trim() || !email.trim()}
          style={[
            styles.primaryButton,
            {
              backgroundColor:
                state.isSubmitting || !name.trim() || !email.trim()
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
                  state.isSubmitting || !name.trim() || !email.trim()
                    ? colorScheme.outline
                    : colorScheme.onPrimary,
              },
            ]}
          >
            {state.isSubmitting ? 'Se salveaza...' : 'Creeaza utilizator'}
          </Text>
        </TouchableOpacity>
      </View>

      <View style={styles.listHeader}>
        <Text style={[styles.sectionTitle, { color: colorScheme.onBackground }]}>
          Utilizatori inregistrati ({state.users.length})
        </Text>
        <TouchableOpacity onPress={onRefresh}>
          <Text style={{ color: colorScheme.primary, fontWeight: '600' }}>Reincarca</Text>
        </TouchableOpacity>
      </View>

      {state.isLoading ? (
        <ActivityIndicator color={colorScheme.primary} style={styles.loader} />
      ) : (
        state.users.map((u) => (
          <View
            key={u.id}
            style={[
              styles.userCard,
              { backgroundColor: colorScheme.surface, borderColor: colorScheme.outline },
            ]}
          >
            <View style={styles.userInfo}>
              <View style={styles.userNameRow}>
                <Text style={[styles.userName, { color: colorScheme.onSurface }]}>
                  {u.name}
                </Text>
                <View
                  style={[
                    styles.roleBadge,
                    {
                      backgroundColor:
                        u.role === UserRole.ADMIN
                          ? colorScheme.tertiary
                          : colorScheme.surfaceVariant,
                    },
                  ]}
                >
                  <Text
                    style={[
                      styles.roleText,
                      {
                        color:
                          u.role === UserRole.ADMIN
                            ? colorScheme.onPrimary
                            : colorScheme.primary,
                      },
                    ]}
                  >
                    {u.role}
                  </Text>
                </View>
              </View>
              <Text style={[styles.userMeta, { color: colorScheme.secondary }]}>
                {u.email}
              </Text>
              <Text style={[styles.userMeta, { color: colorScheme.secondary }]}>
                ID: {u.id} {u.houseId ? `• Casa #${u.houseId}` : '• Fara casa'}
              </Text>
            </View>
            {u.role !== UserRole.ADMIN ? (
              <TouchableOpacity
                onPress={() => onDeleteUser(u.id)}
                style={[styles.deleteButton, { borderColor: colorScheme.error }]}
              >
                <Text style={{ color: colorScheme.error, fontSize: 12, fontWeight: '600' }}>
                  Sterge
                </Text>
              </TouchableOpacity>
            ) : null}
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
  input: {
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
  },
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
  userCard: {
    borderWidth: 1,
    borderRadius: 12,
    padding: 12,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  userInfo: { flex: 1, gap: 3 },
  userNameRow: { flexDirection: 'row', alignItems: 'center', gap: 8 },
  userName: { fontSize: 15, fontWeight: '700' },
  roleBadge: { paddingHorizontal: 8, paddingVertical: 2, borderRadius: 999 },
  roleText: { fontSize: 11, fontWeight: '700' },
  userMeta: { fontSize: 12 },
  deleteButton: {
    borderWidth: 1,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 6,
    marginLeft: 8,
  },
});

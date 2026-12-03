import React from 'react';
import {
  FlatList,
  StyleSheet,
  Text,
  TouchableOpacity,
  View,
  useColorScheme,
} from 'react-native';
import { BatteryProposal } from '../../../domain/model/Models';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';
import { Typography } from '../../theme/Type';
import { ProposalsUiState } from './ProposalsViewModel';

export interface ProposalsScreenProps {
  state: ProposalsUiState;
  onAccept: (proposal: BatteryProposal) => void;
  onReject: (proposal: BatteryProposal) => void;
}

function formatDateTime(iso: string): string {
  try {
    const d = new Date(iso);
    return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  } catch {
    return iso;
  }
}

export const ProposalsScreen: React.FC<ProposalsScreenProps> = ({
  state,
  onAccept,
  onReject,
}) => {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;

  return (
    <View style={[styles.container, { backgroundColor: colorScheme.background }]}>
      <Text style={[Typography.titleLarge, { color: colorScheme.onBackground }]}>
        Propuneri Agent AI (MCP)
      </Text>
      <Text style={[styles.subtitle, { color: colorScheme.secondary }]}>
        Planuri generate de agentul AI pe baza prognozei solare si a varfurilor de pret
      </Text>

      {state.error ? (
        <Text style={[styles.errorText, { color: colorScheme.error }]}>
          {state.error}
        </Text>
      ) : null}

      <FlatList
        data={state.proposals}
        keyExtractor={(item) => item.id}
        contentContainerStyle={styles.listContent}
        ListEmptyComponent={
          <View style={[styles.emptyBox, { borderColor: colorScheme.outline }]}>
            <Text style={{ color: colorScheme.secondary }}>
              Toate propunerile curente au fost procesate.
            </Text>
          </View>
        }
        renderItem={({ item }) => (
          <View
            style={[styles.card, { backgroundColor: colorScheme.surfaceVariant }]}
          >
            <View style={styles.topRow}>
              <View style={[styles.typeBadge, { backgroundColor: colorScheme.primary }]}>
                <Text style={[styles.typeBadgeText, { color: colorScheme.onPrimary }]}>
                  {item.actionType ?? 'SELL_TO_GRID'} • {item.sellPercent}%
                </Text>
              </View>
              <Text style={[styles.timeText, { color: colorScheme.secondary }]}>
                Executie: {formatDateTime(item.executeAt)}
              </Text>
            </View>

            <Text style={[Typography.titleMedium, { color: colorScheme.onSurface }]}>
              {item.description}
            </Text>

            {item.reasoning ? (
              <Text style={[styles.reasoningText, { color: colorScheme.onSurface }]}>
                Justificare AI: {item.reasoning}
              </Text>
            ) : null}

            {item.estimatedProfit != null ? (
              <Text style={[styles.profitText, { color: colorScheme.primary }]}>
                Castig estimat: +{item.estimatedProfit.toFixed(2)} EUR
              </Text>
            ) : null}

            <View style={styles.actionsRow}>
              <TouchableOpacity
                onPress={() => onAccept(item)}
                style={[styles.acceptBtn, { backgroundColor: colorScheme.primary }]}
              >
                <Text style={{ color: colorScheme.onPrimary, fontWeight: '700' }}>
                  Accepta Planul
                </Text>
              </TouchableOpacity>
              <TouchableOpacity
                onPress={() => onReject(item)}
                style={[styles.rejectBtn, { borderColor: colorScheme.outline }]}
              >
                <Text style={{ color: colorScheme.onSurface, fontWeight: '600' }}>
                  Respinge
                </Text>
              </TouchableOpacity>
            </View>
          </View>
        )}
      />

      {state.historyMessages.length > 0 ? (
        <View style={[styles.historyBox, { backgroundColor: colorScheme.surface }]}>
          <Text style={[styles.historyTitle, { color: colorScheme.primary }]}>
            Actiuni recente in aceasta sesiune:
          </Text>
          {state.historyMessages.slice(0, 3).map((msg, idx) => (
            <Text
              key={idx}
              style={[styles.historyItem, { color: colorScheme.onSurface }]}
            >
              • {msg}
            </Text>
          ))}
        </View>
      ) : null}
    </View>
  );
};

const styles = StyleSheet.create({
  container: {
    flex: 1,
    padding: 16,
  },
  subtitle: {
    fontSize: 13,
    marginTop: 2,
    marginBottom: 12,
  },
  errorText: {
    marginBottom: 8,
    fontSize: 13,
  },
  listContent: {
    gap: 12,
    paddingBottom: 20,
  },
  emptyBox: {
    padding: 20,
    borderRadius: 12,
    borderWidth: 1,
    alignItems: 'center',
    marginTop: 16,
  },
  card: {
    padding: 14,
    borderRadius: 12,
    gap: 8,
  },
  topRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  typeBadge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 10,
  },
  typeBadgeText: {
    fontSize: 11,
    fontWeight: '700',
  },
  timeText: {
    fontSize: 12,
    fontWeight: '600',
  },
  reasoningText: {
    fontSize: 13,
    lineHeight: 18,
  },
  profitText: {
    fontSize: 14,
    fontWeight: '700',
  },
  actionsRow: {
    flexDirection: 'row',
    gap: 10,
    marginTop: 4,
  },
  acceptBtn: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 18,
    alignItems: 'center',
  },
  rejectBtn: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 18,
    borderWidth: 1,
    alignItems: 'center',
  },
  historyBox: {
    padding: 12,
    borderRadius: 10,
    marginTop: 8,
    gap: 4,
  },
  historyTitle: {
    fontSize: 12,
    fontWeight: '700',
  },
  historyItem: {
    fontSize: 12,
  },
});

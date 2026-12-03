import React from 'react';
import { StyleSheet, Text, TouchableOpacity, View, useColorScheme } from 'react-native';
import { DarkColorScheme, LightColorScheme } from '../../theme/Theme';

export type UserTabKey = 'home' | 'forecast' | 'proposals' | 'settings';
export type AdminTabKey = 'users' | 'houses';
export type AppTabKey = UserTabKey | AdminTabKey;

export interface BottomTabItem<K extends string = AppTabKey> {
  key: K;
  label: string;
  badgeCount?: number;
}

export interface BottomTabBarProps<K extends string = AppTabKey> {
  tabs: BottomTabItem<K>[];
  activeTab: K;
  onSelectTab: (tab: K) => void;
}

export function BottomTabBar<K extends string = AppTabKey>({
  tabs,
  activeTab,
  onSelectTab,
}: BottomTabBarProps<K>) {
  const colorScheme = useColorScheme() === 'dark' ? DarkColorScheme : LightColorScheme;

  return (
    <View
      style={[
        styles.bar,
        {
          backgroundColor: colorScheme.surface,
          borderTopColor: colorScheme.outline,
        },
      ]}
    >
      {tabs.map((tab) => {
        const isActive = tab.key === activeTab;
        return (
          <TouchableOpacity
            key={tab.key}
            onPress={() => onSelectTab(tab.key)}
            style={[
              styles.tabItem,
              isActive && { backgroundColor: colorScheme.surfaceVariant },
            ]}
          >
            <View style={styles.labelRow}>
              <Text
                style={[
                  styles.tabText,
                  {
                    color: isActive ? colorScheme.primary : colorScheme.onSurface,
                    fontWeight: isActive ? '700' : '500',
                  },
                ]}
              >
                {tab.label}
              </Text>
              {tab.badgeCount != null && tab.badgeCount > 0 ? (
                <View style={[styles.badge, { backgroundColor: colorScheme.primary }]}>
                  <Text style={[styles.badgeText, { color: colorScheme.onPrimary }]}>
                    {tab.badgeCount}
                  </Text>
                </View>
              ) : null}
            </View>
          </TouchableOpacity>
        );
      })}
    </View>
  );
};

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    borderTopWidth: 1,
    paddingHorizontal: 8,
    paddingVertical: 8,
    gap: 6,
  },
  tabItem: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 10,
    borderRadius: 12,
  },
  labelRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  tabText: {
    fontSize: 13,
  },
  badge: {
    minWidth: 18,
    height: 18,
    borderRadius: 9,
    paddingHorizontal: 5,
    alignItems: 'center',
    justifyContent: 'center',
  },
  badgeText: {
    fontSize: 11,
    fontWeight: '700',
  },
});

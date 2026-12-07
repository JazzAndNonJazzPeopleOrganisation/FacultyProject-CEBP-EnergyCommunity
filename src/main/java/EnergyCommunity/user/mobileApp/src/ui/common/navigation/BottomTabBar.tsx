import React from 'react';
import { StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { useAppTheme } from '../../theme/ThemeContext';
import { TabIcon } from './TabIcon';

export type UserTabKey = 'forecast' | 'proposals' | 'home' | 'settings' | 'profile';
export type AdminTabKey = 'users' | 'houses' | 'stats';
export type AppTabKey = UserTabKey | AdminTabKey;

export interface BottomTabItem<K extends AppTabKey = AppTabKey> {
  key: K;
  label: string;
  badgeCount?: number;
}

export interface BottomTabBarProps<K extends AppTabKey = AppTabKey> {
  tabs: BottomTabItem<K>[];
  activeTab: K;
  onSelectTab: (tab: K) => void;
  isDark?: boolean;
}

export function BottomTabBar<K extends AppTabKey = AppTabKey>({
  tabs,
  activeTab,
  onSelectTab,
  isDark,
}: BottomTabBarProps<K>) {
  const theme = useAppTheme();
  const dark = isDark ?? theme.isDark;
  const colorScheme = theme.colorScheme;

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
            accessibilityLabel={tab.label}
            onPress={() => onSelectTab(tab.key)}
            style={[
              styles.tabItem,
              isActive && { backgroundColor: colorScheme.surfaceVariant },
            ]}
          >
            <View style={[styles.iconWrap, !isActive && styles.inactiveIcon]}>
              <TabIcon tabKey={tab.key} isDark={dark} size={24} />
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
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    borderTopWidth: 1,
    paddingHorizontal: 10,
    paddingVertical: 8,
    gap: 6,
  },
  tabItem: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 10,
    borderRadius: 14,
  },
  iconWrap: {
    position: 'relative',
    alignItems: 'center',
    justifyContent: 'center',
  },
  inactiveIcon: {
    opacity: 0.6,
  },
  badge: {
    position: 'absolute',
    top: -6,
    right: -10,
    minWidth: 17,
    height: 17,
    borderRadius: 9,
    paddingHorizontal: 4,
    alignItems: 'center',
    justifyContent: 'center',
  },
  badgeText: {
    fontSize: 10,
    fontWeight: '700',
  },
});

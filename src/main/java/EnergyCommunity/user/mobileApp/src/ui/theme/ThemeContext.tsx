import React, { createContext, useContext, useMemo, useState } from 'react';
import { useColorScheme } from 'react-native';
import { ColorScheme, DarkColorScheme, LightColorScheme } from './Theme';

export interface ThemeContextValue {
  isDark: boolean;
  colorScheme: ColorScheme;
  toggleTheme: () => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

export const ThemeProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const systemDark = useColorScheme() === 'dark';
  const [isDark, setIsDark] = useState<boolean>(systemDark);

  const value = useMemo<ThemeContextValue>(
    () => ({
      isDark,
      colorScheme: isDark ? DarkColorScheme : LightColorScheme,
      toggleTheme: () => setIsDark((prev) => !prev),
    }),
    [isDark],
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
};

export function useAppTheme(): ThemeContextValue {
  const ctx = useContext(ThemeContext);
  if (!ctx) {
    throw new Error('useAppTheme must be used within a ThemeProvider');
  }
  return ctx;
}

import {
  Amber40,
  Amber80,
  Emerald40,
  Emerald80,
  Slate40,
  Slate80,
} from './Color';

export interface ColorScheme {
  primary: string;
  onPrimary: string;
  secondary: string;
  tertiary: string;
  background: string;
  surface: string;
  surfaceVariant: string;
  onBackground: string;
  onSurface: string;
  outline: string;
  error: string;
}

export const LightColorScheme: ColorScheme = {
  primary: Emerald40,
  onPrimary: '#FFFFFF',
  secondary: Slate40,
  tertiary: Amber40,
  background: '#F8FAFC',
  surface: '#FFFFFF',
  surfaceVariant: '#ECFDF5',
  onBackground: '#0F172A',
  onSurface: '#0F172A',
  outline: '#CBD5E1',
  error: '#DC2626',
};

export const DarkColorScheme: ColorScheme = {
  primary: Emerald80,
  onPrimary: '#064E3B',
  secondary: Slate80,
  tertiary: Amber80,
  background: '#0F172A',
  surface: '#1E293B',
  surfaceVariant: '#064E3B',
  onBackground: '#F8FAFC',
  onSurface: '#F8FAFC',
  outline: '#475569',
  error: '#F87171',
};

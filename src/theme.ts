import {useColorScheme} from 'react-native';
import {usePrefs} from './prefs';

export interface Palette {
  dark: boolean;
  bg: string;
  surface: string;
  surfaceAlt: string;
  text: string;
  sub: string;
  primary: string;
  onPrimary: string;
  line: string;
  navy: string;
  navyMuted: string;
  onNavy: string;
  accent: string;
  green: string;
  red: string;
  missed: string;
  star: string;
}

const shared = {
  navy: '#14172F',
  navyMuted: '#AEB3D6',
  onNavy: '#0B1030',
  accent: '#5AC8FA',
  green: '#1B8A4B',
  red: '#E5453A',
  missed: '#D32F2F',
  star: '#E8A800',
};

export const DARK: Palette = {
  ...shared,
  dark: true,
  bg: '#14172F',
  surface: '#1E2245',
  surfaceAlt: '#2A2F55',
  text: '#FFFFFF',
  sub: '#B4B8D6',
  primary: '#5AC8FA',
  onPrimary: '#0B1030',
  line: '#2A2F55',
  navy: '#0C0F24',
};
export const LIGHT: Palette = {
  ...shared,
  dark: false,
  bg: '#F5F6FB',
  surface: '#FFFFFF',
  surfaceAlt: '#E3E6F4',
  text: '#1A1D33',
  sub: '#5A5F7D',
  primary: '#0A84C6',
  onPrimary: '#FFFFFF',
  line: '#DADDEE',
};

export function useTheme(): Palette {
  const scheme = useColorScheme();
  const {get} = usePrefs();
  const mode = get('theme_mode');
  if (mode === 1) return DARK;
  if (mode === 2) return LIGHT;
  return scheme === 'dark' ? DARK : LIGHT;
}

export const BLACK = {bg: '#000000', btn: '#333333', dim: '#9A9A9A'};

import React, {memo} from 'react';
import Svg, {Circle, Path, Rect} from 'react-native-svg';

/** Simple 24×24 line icons drawn with react-native-svg (crisp at any size, same on every phone). */
const P = {
  phone: () => <Path d="M5 4h4l2 5-2.5 1.5a11 11 0 005 5L15 13l5 2v4a2 2 0 01-2 2A16 16 0 013 6a2 2 0 012-2z" />,
  phoneEnd: () => <Path d="M3 14.5c5-4.7 13-4.7 18 0l-2.2 2.8-3.6-1.4v-2.6a9.5 9.5 0 00-6.4 0v2.6l-3.6 1.4z" />,
  message: () => <Path d="M4 5h16v11H9l-5 4z" />,
  clock: () => (
    <>
      <Circle cx={12} cy={12} r={9} />
      <Path d="M12 7v5l3 2" />
    </>
  ),
  star: () => <Path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z" />,
  starFilled: f => <Path fill={f} d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z" />,
  user: () => (
    <>
      <Circle cx={12} cy={8} r={4} />
      <Path d="M4 21c1-4 4.5-6 8-6s7 2 8 6" />
    </>
  ),
  userPlus: () => (
    <>
      <Circle cx={10} cy={8} r={4} />
      <Path d="M3 21c1-4 4-6 7-6s5 1 6.5 3M19 8v6M16 11h6" />
    </>
  ),
  keypad: f => (
    <>
      {[5, 12, 19].map(x => [5, 11, 17].map(y => <Circle key={`${x}${y}`} cx={x} cy={y} r={1.4} fill={f} />))}
      <Circle cx={12} cy={22} r={1.4} fill={f} />
    </>
  ),
  settings: () => (
    <>
      <Circle cx={12} cy={12} r={3} />
      <Path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1" />
    </>
  ),
  back: () => <Path d="M15 5l-7 7 7 7" />,
  chevron: () => <Path d="M9 5l7 7-7 7" />,
  more: f => (
    <>
      <Circle cx={12} cy={5} r={1.6} fill={f} />
      <Circle cx={12} cy={12} r={1.6} fill={f} />
      <Circle cx={12} cy={19} r={1.6} fill={f} />
    </>
  ),
  search: () => (
    <>
      <Circle cx={11} cy={11} r={7} />
      <Path d="M20 20l-4-4" />
    </>
  ),
  block: () => (
    <>
      <Circle cx={12} cy={12} r={9} />
      <Path d="M5.6 5.6l12.8 12.8" />
    </>
  ),
  trash: () => <Path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13" />,
  edit: () => <Path d="M4 20h4L19 9l-4-4L4 16zM13 7l4 4" />,
  share: () => (
    <>
      <Circle cx={6} cy={12} r={2.5} />
      <Circle cx={18} cy={6} r={2.5} />
      <Circle cx={18} cy={18} r={2.5} />
      <Path d="M8.2 10.8l7.6-3.6M8.2 13.2l7.6 3.6" />
    </>
  ),
  plus: () => <Path d="M12 5v14M5 12h14" />,
  close: () => <Path d="M6 6l12 12M18 6L6 18" />,
  check: () => <Path d="M5 12l5 5 9-10" />,
  mic: () => (
    <>
      <Rect x={9} y={3} width={6} height={11} rx={3} />
      <Path d="M5 11a7 7 0 0014 0M12 18v3" />
    </>
  ),
  micOff: () => (
    <>
      <Path d="M15 10V6a3 3 0 00-6 0v5a3 3 0 004.5 2.6M5 11a7 7 0 0011 5.7M19 11a7 7 0 01-.6 2.8M12 18v3M3 3l18 18" />
    </>
  ),
  speaker: () => <Path d="M4 9h4l5-4v14l-5-4H4zM16.5 8.5a5 5 0 010 7M19 6a8.5 8.5 0 010 12" />,
  bluetooth: () => <Path d="M7 7l10 10-5 4V3l5 4L7 17" />,
  headset: () => <Path d="M4 15v-3a8 8 0 0116 0v3M4 15h3v5H4zM17 15h3v5h-3z" />,
  pause: () => <Path d="M9 5v14M15 5v14" />,
  merge: () => <Path d="M6 4v5a6 6 0 006 6v5M18 4v5a6 6 0 01-6 6" />,
  swap: () => <Path d="M7 4L3 8l4 4M3 8h14M17 12l4 4-4 4M21 16H7" />,
  record: f => <Circle cx={12} cy={12} r={6} fill={f} />,
  people: () => (
    <>
      <Circle cx={9} cy={8} r={3.5} />
      <Path d="M2.5 20c.8-3.5 3.4-5.5 6.5-5.5s5.7 2 6.5 5.5M16 4.5a3.5 3.5 0 010 7M18 14.8c2 .7 3.2 2.5 3.5 5.2" />
    </>
  ),
  backspace: () => <Path d="M8 5h12v14H8l-6-7zM12 9l5 5M17 9l-5 5" />,
  info: () => (
    <>
      <Circle cx={12} cy={12} r={9} />
      <Path d="M12 11v6M12 7.5v.5" />
    </>
  ),
  download: () => <Path d="M12 4v11M7 10l5 5 5-5M5 20h14" />,
  voicemail: () => (
    <>
      <Circle cx={6.5} cy={12} r={3.5} />
      <Circle cx={17.5} cy={12} r={3.5} />
      <Path d="M6.5 15.5h11" />
    </>
  ),
  incoming: () => <Path d="M17 7L7 17M7 9v8h8" />,
  outgoing: () => <Path d="M7 17L17 7M9 7h8v8" />,
  missed: () => <Path d="M4 7l7 7 4-4 5 5M16 15h4v-4" />,
  sun: () => (
    <>
      <Circle cx={12} cy={12} r={4} />
      <Path d="M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.4 1.4M17.6 17.6L19 19M5 19l1.4-1.4M17.6 6.4L19 5" />
    </>
  ),
  bell: () => <Path d="M6 16V11a6 6 0 0112 0v5l2 2H4zM10 21h4" />,
} satisfies Record<string, (fill: string) => React.ReactNode>;

export type IconName = keyof typeof P;
export const ICONS = Object.keys(P) as IconName[];

export const Icon = memo(function Icon({name, size = 24, color, strokeWidth = 2}: {name: IconName; size?: number; color: string; strokeWidth?: number}) {
  return (
    <Svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth={strokeWidth} strokeLinecap="round" strokeLinejoin="round">
      {(P[name] as (fill: string) => React.ReactNode)(color)}
    </Svg>
  );
});

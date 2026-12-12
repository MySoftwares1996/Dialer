import React, {createContext, memo, useCallback, useContext, useEffect, useMemo, useRef, useState} from 'react';
import {Animated, Easing, Keyboard, LayoutChangeEvent, NativeScrollEvent, NativeSyntheticEvent, Pressable, Text, View, ViewStyle} from 'react-native';
import {Palette, useTheme} from '../theme';
import {Icon, IconName} from './Icon';
import {Tap} from './Tap';

/** Bottom padding for scrolling screens so their last row can scroll clear of the floating bar. */
export const BAR_SPACE = 100;

const FULL_H = 66;
const MINI_H = 52;
const SIDE = 14;
const BOTTOM = 14;

/** What each tab screen gets from the bar: a scroll listener, and a counter that asks it to open its search. */
interface BarCtx {
  onScroll?: (e: NativeSyntheticEvent<NativeScrollEvent>) => void;
  searchSeq: number;
}
const BarContext = createContext<BarCtx>({searchSeq: 0});
export const useBar = () => useContext(BarContext);

export interface BarTab {
  id: number;
  icon: IconName;
  activeIcon?: IconName;
  label: string;
  /** The screen has a search field the mini bar's search button can open. */
  search?: boolean;
}

/** Frosted-glass surface: nearly opaque so text behind stays readable, with a light rim and a soft shadow. */
function glass(t: Palette): ViewStyle {
  return {
    backgroundColor: t.dark ? 'rgba(38,43,84,0.94)' : 'rgba(255,255,255,0.94)',
    borderWidth: 1,
    borderColor: t.dark ? 'rgba(255,255,255,0.12)' : 'rgba(20,23,47,0.07)',
    elevation: 10,
    shadowColor: '#14172F',
    shadowOpacity: 0.18,
    shadowRadius: 16,
    shadowOffset: {width: 0, height: 6},
  };
}

/**
 * Floating glass tab bar that shrinks to a small pill (current tab + search) while you scroll down a list,
 * and comes back when you scroll up, reach the top, tap the pill, or switch tabs.
 * All motion runs on the native driver. Children are the tab screens; wrap each in <BarScope id=…>.
 */
export function useGlassBar(tabs: BarTab[], current: number, onSelect: (id: number) => void) {
  const t = useTheme();
  const [collapsed, setCollapsed] = useState(false);
  const [keyboard, setKeyboard] = useState(false);
  const [search, setSearch] = useState({tab: -1, seq: 0});
  const anim = useRef(new Animated.Value(0)).current; // 0 = full bar, 1 = mini pill
  const collapsedRef = useRef(false);
  const lastY = useRef<Record<number, number>>({});

  const setMode = useCallback(
    (c: boolean) => {
      if (collapsedRef.current === c) return;
      collapsedRef.current = c;
      setCollapsed(c);
      Animated.spring(anim, {toValue: c ? 1 : 0, useNativeDriver: true, speed: 18, bounciness: c ? 0 : 5}).start();
    },
    [anim],
  );

  // The bar would ride up on top of the keyboard: hide it while typing.
  useEffect(() => {
    const show = Keyboard.addListener('keyboardDidShow', () => setKeyboard(true));
    const hide = Keyboard.addListener('keyboardDidHide', () => setKeyboard(false));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);

  // Switching tabs always shows the full bar.
  useEffect(() => setMode(false), [current, setMode]);

  const scrollFor = useMemo(() => {
    const map: Record<number, (e: NativeSyntheticEvent<NativeScrollEvent>) => void> = {};
    for (const tab of tabs) {
      map[tab.id] = e => {
        const y = e.nativeEvent.contentOffset.y;
        const dy = y - (lastY.current[tab.id] ?? 0);
        lastY.current[tab.id] = y;
        if (y < 40) setMode(false);
        else if (dy > 6) setMode(true);
        else if (dy < -12) setMode(false);
      };
    }
    return map;
    // tabs is a module constant; ids never change
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [setMode]);

  const scope = useCallback(
    (id: number, child: React.ReactNode) => (
      <BarContext.Provider value={{onScroll: scrollFor[id], searchSeq: search.tab === id ? search.seq : 0}}>{child}</BarContext.Provider>
    ),
    [scrollFor, search],
  );

  const cur = tabs.find(x => x.id === current) ?? tabs[0];
  const openSearch = () => {
    setMode(false);
    setSearch(s => ({tab: current, seq: s.seq + 1}));
  };

  const bar = keyboard ? null : (
    <View pointerEvents="box-none" style={{position: 'absolute', left: 0, right: 0, bottom: 0, height: FULL_H + BOTTOM + 8}}>
      <Animated.View
        pointerEvents={collapsed ? 'none' : 'auto'}
        importantForAccessibility={collapsed ? 'no-hide-descendants' : 'auto'}
        style={{
          position: 'absolute', left: SIDE, right: SIDE, bottom: BOTTOM,
          opacity: anim.interpolate({inputRange: [0, 0.6], outputRange: [1, 0], extrapolate: 'clamp'}),
          transform: [
            {translateY: anim.interpolate({inputRange: [0, 1], outputRange: [0, 18]})},
            {scale: anim.interpolate({inputRange: [0, 1], outputRange: [1, 0.9]})},
          ],
        }}>
        <FullBar t={t} tabs={tabs} current={current} onSelect={onSelect} />
      </Animated.View>

      <Animated.View
        pointerEvents={collapsed ? 'box-none' : 'none'}
        importantForAccessibility={collapsed ? 'auto' : 'no-hide-descendants'}
        style={{
          position: 'absolute', left: SIDE, right: SIDE, bottom: BOTTOM + (FULL_H - MINI_H) / 2, height: MINI_H,
          flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between',
          opacity: anim.interpolate({inputRange: [0.4, 1], outputRange: [0, 1], extrapolate: 'clamp'}),
          transform: [{scale: anim.interpolate({inputRange: [0, 1], outputRange: [0.85, 1]})}],
        }}>
        <Tap
          onPress={() => setMode(false)}
          accessibilityRole="button"
          accessibilityLabel={`Show tabs (now on ${cur.label})`}
          scaleTo={0.92}
          style={[glass(t), {height: MINI_H, borderRadius: MINI_H / 2, flexDirection: 'row', alignItems: 'center', paddingLeft: 14, paddingRight: 18}]}>
          <Icon name={cur.activeIcon ?? cur.icon} size={22} color={t.primary} />
          <Text style={{color: t.primary, fontSize: 15, fontWeight: '700', marginLeft: 8}}>{cur.label}</Text>
        </Tap>
        {cur.search ? (
          <Tap
            onPress={openSearch}
            accessibilityRole="button"
            accessibilityLabel={`Search ${cur.label.toLowerCase()}`}
            scaleTo={0.9}
            style={[glass(t), {width: MINI_H, height: MINI_H, borderRadius: MINI_H / 2, alignItems: 'center', justifyContent: 'center'}]}>
            <Icon name="search" size={22} color={t.text} />
          </Tap>
        ) : null}
      </Animated.View>
    </View>
  );

  return {bar, scope};
}

/** The full bar: every tab with its name, and a glass bubble that slides to the selected one. */
const FullBar = memo(function FullBar({t, tabs, current, onSelect}: {t: Palette; tabs: BarTab[]; current: number; onSelect: (id: number) => void}) {
  const [w, setW] = useState(0);
  const index = Math.max(0, tabs.findIndex(x => x.id === current));
  const x = useRef(new Animated.Value(index)).current;
  useEffect(() => {
    Animated.timing(x, {toValue: index, duration: 260, easing: Easing.out(Easing.back(1.1)), useNativeDriver: true}).start();
  }, [index, x]);
  const cell = w / tabs.length;
  return (
    <View
      onLayout={(e: LayoutChangeEvent) => setW(e.nativeEvent.layout.width - 14)} // minus 2×6 padding and 2×1 border
      style={[glass(t), {height: FULL_H, borderRadius: FULL_H / 2, flexDirection: 'row', alignItems: 'center', paddingHorizontal: 6}]}>
      {w > 0 ? (
        <Animated.View
          pointerEvents="none"
          style={{
            position: 'absolute', left: 6, top: 5, bottom: 5, width: cell, borderRadius: (FULL_H - 10) / 2,
            backgroundColor: t.primary + (t.dark ? '33' : '1F'),
            borderWidth: 1, borderColor: t.dark ? 'rgba(255,255,255,0.10)' : 'rgba(255,255,255,0.9)',
            transform: [{translateX: x.interpolate({inputRange: [0, Math.max(1, tabs.length - 1)], outputRange: [0, cell * Math.max(1, tabs.length - 1)]})}],
          }}
        />
      ) : null}
      {tabs.map(tab => {
        const on = tab.id === current;
        return (
          <Pressable
            key={tab.id}
            accessibilityRole="tab"
            accessibilityLabel={tab.label}
            accessibilityState={{selected: on}}
            onPress={() => onSelect(tab.id)}
            style={{flex: 1, height: FULL_H - 10, alignItems: 'center', justifyContent: 'center'}}>
            <Icon name={on ? tab.activeIcon ?? tab.icon : tab.icon} size={24} color={on ? t.primary : t.sub} />
            <Text style={{fontSize: 11.5, marginTop: 3, color: on ? t.primary : t.sub, fontWeight: on ? '700' : '400'}}>{tab.label}</Text>
          </Pressable>
        );
      })}
    </View>
  );
});

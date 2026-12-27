import React, {createContext, memo, useCallback, useContext, useEffect, useMemo, useRef, useState} from 'react';
import {Animated, Easing, Keyboard, LayoutChangeEvent, NativeScrollEvent, NativeSyntheticEvent, Pressable, Text, View} from 'react-native';
import {Palette, useTheme} from '../theme';
import {Icon, IconName} from './Icon';
import {Tap} from './Tap';
import {Glass} from './glass';
import {motionMs} from '../motion';

/** Bottom padding for scrolling screens so their last row can scroll clear of the floating bar. */
export const BAR_SPACE = 132; // the floating bar plus room, so the last row can scroll clear of it

const FULL_H = 66;
const MINI_H = 52;
const SIDE = 14;
const BOTTOM = 14;
const PAD = 6; // space between the bar's edge and the pills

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
      if (motionMs(1) === 0) {
        anim.setValue(c ? 1 : 0);
        return;
      }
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

  // One stable context value per tab, so a bar re-render never re-renders the list inside it.
  const values = useMemo(() => {
    const map: Record<number, BarCtx> = {};
    for (const tab of tabs) map[tab.id] = {onScroll: scrollFor[tab.id], searchSeq: search.tab === tab.id ? search.seq : 0};
    return map;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scrollFor, search]);
  const scope = useCallback((id: number, child: React.ReactNode) => <BarContext.Provider value={values[id]}>{child}</BarContext.Provider>, [values]);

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
        <Tap onPress={() => setMode(false)} accessibilityRole="button" accessibilityLabel={`Show tabs (now on ${cur.label})`} scaleTo={0.92}>
          <Glass blur radius={MINI_H / 2} style={{height: MINI_H, flexDirection: 'row', alignItems: 'center', paddingLeft: 14, paddingRight: 18}}>
            <Icon name={cur.activeIcon ?? cur.icon} size={22} color={t.primary} />
            <Text style={{color: t.primary, fontSize: 15, fontWeight: '700', marginLeft: 8}}>{cur.label}</Text>
          </Glass>
        </Tap>
        {cur.search ? (
          <Tap onPress={openSearch} accessibilityRole="button" accessibilityLabel={`Search ${cur.label.toLowerCase()}`} scaleTo={0.9}>
            <Glass blur radius={MINI_H / 2} style={{width: MINI_H, height: MINI_H, alignItems: 'center', justifyContent: 'center'}}>
              <Icon name="search" size={22} color={t.text} />
            </Glass>
          </Tap>
        ) : null}
      </Animated.View>
    </View>
  );

  return {bar, scope};
}

/**
 * The full bar in the "expanding pill" style: every tab is an icon, and the selected one grows into a pill that also
 * shows its name. Switching tabs animates the old pill shrinking while the new one grows.
 */
const FullBar = memo(function FullBar({t, tabs, current, onSelect}: {t: Palette; tabs: BarTab[]; current: number; onSelect: (id: number) => void}) {
  const [w, setW] = useState(0);
  // One 0..1 progress value per tab: 1 = open pill, 0 = icon only. These drive widths, so they run on the JS driver.
  const progress = useRef(tabs.map(x => new Animated.Value(x.id === current ? 1 : 0))).current;
  useEffect(() => {
    tabs.forEach((tab, i) => {
      Animated.timing(progress[i], {toValue: tab.id === current ? 1 : 0, duration: motionMs(260), easing: Easing.out(Easing.cubic), useNativeDriver: false}).start();
    });
  }, [current, tabs, progress]);

  const inner = Math.max(0, w - 2 * PAD);
  const openW = Math.min(158, inner * 0.4);
  const closedW = tabs.length > 1 ? (inner - openW) / (tabs.length - 1) : inner;
  const labelMax = Math.max(0, openW - 2 * 14 - 24 - 6);
  return (
    <Glass
      blur
      radius={FULL_H / 2}
      onLayout={(e: LayoutChangeEvent) => setW(e.nativeEvent.layout.width)}
      style={{height: FULL_H, flexDirection: 'row', alignItems: 'center', paddingHorizontal: PAD}}>
      {w > 0
        ? tabs.map((tab, i) => {
            const on = tab.id === current;
            const p = progress[i];
            return (
              <Animated.View
                key={tab.id}
                style={{
                  width: p.interpolate({inputRange: [0, 1], outputRange: [closedW, openW]}),
                  height: FULL_H - 2 * PAD,
                  borderRadius: (FULL_H - 2 * PAD) / 2,
                  overflow: 'hidden',
                  backgroundColor: p.interpolate({inputRange: [0, 1], outputRange: [t.dark ? 'rgba(255,255,255,0)' : 'rgba(7,98,212,0)', t.dark ? 'rgba(255,255,255,0.16)' : 'rgba(7,98,212,0.14)']}),
                }}>
                <Pressable
                  accessibilityRole="tab"
                  accessibilityLabel={tab.label}
                  accessibilityState={{selected: on}}
                  onPress={() => onSelect(tab.id)}
                  style={{flex: 1, flexDirection: 'row', alignItems: 'center', justifyContent: 'center'}}>
                  <Icon name={on ? tab.activeIcon ?? tab.icon : tab.icon} size={24} color={on ? t.primary : t.text} />
                  <Animated.View style={{width: p.interpolate({inputRange: [0, 1], outputRange: [0, labelMax + 6]}), paddingLeft: 6, opacity: p, overflow: 'hidden'}}>
                    <Text numberOfLines={1} style={{fontSize: 14.5, color: t.primary, fontWeight: '700'}}>{tab.label}</Text>
                  </Animated.View>
                </Pressable>
              </Animated.View>
            );
          })
        : null}
    </Glass>
  );
});

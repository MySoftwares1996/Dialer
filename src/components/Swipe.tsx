import React, {useEffect, useRef, useState} from 'react';
import {Animated, Pressable, Text, View, useWindowDimensions} from 'react-native';
import Swipeable from 'react-native-gesture-handler/Swipeable';
import {Icon, IconName} from './Icon';
import {Native} from '../native';

export interface SwipeAction {
  icon: IconName;
  label: string;
  color: string;
  onPress: () => void;
}

// Only one row stays open at a time, like iOS Mail.
let openRow: Swipeable | null = null;

/**
 * Swipe a row right for its main action, left to reveal buttons. Built on gesture-handler's Swipeable.
 * The main action needs a deliberate swipe (about 40% of the row) and runs once the row has slid open.
 * A mostly vertical drag fails the swipe, so list scrolling is never taken over.
 */
export function SwipeRow({
  children, enabled = true, start, end, radius = 0,
}: {
  children: React.ReactNode; enabled?: boolean; start?: SwipeAction; end?: SwipeAction[]; radius?: number;
}) {
  const ref = useRef<Swipeable>(null);
  const self = useRef<Swipeable | null>(null);
  const {width} = useWindowDimensions();
  // The action icons are SVGs: build them only while a swipe is under way, so idle rows stay cheap to scroll.
  const [armed, setArmed] = useState(false);
  // Forget this row if it goes away while open (deleted, filtered out, list re-rendered).
  useEffect(() => () => {
    if (openRow && openRow === self.current) openRow = null;
  }, []);
  if (!enabled) return <>{children}</>;
  const close = () => ref.current?.close();
  return (
    <Swipeable
      ref={ref}
      friction={1}
      leftThreshold={Math.max(110, (width - 32) * 0.4)}
      rightThreshold={48}
      overshootRight={false}
      dragOffsetFromLeftEdge={18}
      dragOffsetFromRightEdge={18}
      failOffsetY={[-12, 12]}
      containerStyle={{borderRadius: radius}}
      onSwipeableOpenStartDrag={() => setArmed(true)}
      onSwipeableWillOpen={dir => {
        setArmed(true);
        if (openRow && openRow !== ref.current) openRow.close();
        openRow = ref.current;
        self.current = ref.current;
        if (dir === 'left' && start) Native.haptic().catch(() => {});
      }}
      onSwipeableOpen={dir => {
        if (dir === 'left' && start) {
          start.onPress();
          close();
        }
      }}
      onSwipeableClose={() => {
        setArmed(false);
        if (openRow === ref.current) openRow = null;
      }}
      renderLeftActions={
        start
          ? (_p, drag) => (
              <View style={{flex: 1, backgroundColor: start.color, justifyContent: 'center', paddingLeft: 26}}>
                {armed ? <Animated.View style={{flexDirection: 'row', alignItems: 'center', transform: [{scale: drag.interpolate({inputRange: [0, 90, 160], outputRange: [0.6, 1, 1.12], extrapolate: 'clamp'})}]}}>
                  <Icon name={start.icon} size={24} color="#fff" />
                  <Text style={{color: '#fff', fontWeight: '700', fontSize: 15, marginLeft: 8}}>{start.label}</Text>
                </Animated.View> : null}
              </View>
            )
          : undefined
      }
      renderRightActions={
        end && end.length
          ? (_p, drag) => (
              <View style={{flexDirection: 'row', width: end.length * 78}}>
                {end.map((a, i) => (
                  <Animated.View
                    key={a.label}
                    style={{flex: 1, transform: [{translateX: drag.interpolate({inputRange: [-end.length * 78, 0], outputRange: [0, (end.length - i) * 78], extrapolate: 'clamp'})}]}}>
                    {armed ? <Pressable
                      accessibilityRole="button"
                      accessibilityLabel={a.label}
                      onPress={() => {
                        close();
                        a.onPress();
                      }}
                      style={{flex: 1, backgroundColor: a.color, alignItems: 'center', justifyContent: 'center'}}>
                      <Icon name={a.icon} size={22} color="#fff" />
                      <Text style={{color: '#fff', fontSize: 12.5, fontWeight: '600', marginTop: 3}}>{a.label}</Text>
                    </Pressable> : null}
                  </Animated.View>
                ))}
              </View>
            )
          : undefined
      }>
      {children}
    </Swipeable>
  );
}

import React, {useRef} from 'react';
import {Animated, Pressable, Text, View} from 'react-native';
import Swipeable from 'react-native-gesture-handler/Swipeable';
import {Icon, IconName} from './Icon';

export interface SwipeAction {
  icon: IconName;
  label: string;
  color: string;
  onPress: () => void;
}

// Only one row stays open at a time, like iOS Mail.
let openRow: Swipeable | null = null;

/**
 * Swipe a row right for its main action (runs as soon as the row opens), left to reveal buttons.
 * Built on gesture-handler's Swipeable, so vertical scrolling is never stolen.
 */
export function SwipeRow({
  children, enabled = true, start, end, radius = 0,
}: {
  children: React.ReactNode; enabled?: boolean; start?: SwipeAction; end?: SwipeAction[]; radius?: number;
}) {
  const ref = useRef<Swipeable>(null);
  if (!enabled) return <>{children}</>;
  const close = () => ref.current?.close();
  return (
    <Swipeable
      ref={ref}
      friction={1.6}
      leftThreshold={86}
      rightThreshold={50}
      overshootRight={false}
      containerStyle={{borderRadius: radius}}
      onSwipeableWillOpen={() => {
        if (openRow && openRow !== ref.current) openRow.close();
        openRow = ref.current;
      }}
      onSwipeableOpen={dir => {
        if (dir === 'left' && start) {
          start.onPress();
          close();
        }
      }}
      onSwipeableClose={() => {
        if (openRow === ref.current) openRow = null;
      }}
      renderLeftActions={
        start
          ? (_p, drag) => (
              <View style={{flex: 1, backgroundColor: start.color, justifyContent: 'center', paddingLeft: 26}}>
                <Animated.View style={{flexDirection: 'row', alignItems: 'center', transform: [{scale: drag.interpolate({inputRange: [0, 90, 160], outputRange: [0.6, 1, 1.12], extrapolate: 'clamp'})}]}}>
                  <Icon name={start.icon} size={24} color="#fff" />
                  <Text style={{color: '#fff', fontWeight: '700', fontSize: 15, marginLeft: 8}}>{start.label}</Text>
                </Animated.View>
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
                    <Pressable
                      accessibilityRole="button"
                      accessibilityLabel={a.label}
                      onPress={() => {
                        close();
                        a.onPress();
                      }}
                      style={{flex: 1, backgroundColor: a.color, alignItems: 'center', justifyContent: 'center'}}>
                      <Icon name={a.icon} size={22} color="#fff" />
                      <Text style={{color: '#fff', fontSize: 12.5, fontWeight: '600', marginTop: 3}}>{a.label}</Text>
                    </Pressable>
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

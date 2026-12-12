import React, {useRef} from 'react';
import {Animated, PanResponder, Text, View} from 'react-native';
import {useTheme} from '../theme';

/** Swipe right/left past a threshold to trigger an action; the row always springs back. */
export function SwipeRow({
  children, onSwipeRight, onSwipeLeft, rightIcon = '📞', leftIcon = '✉️', enabled = true,
}: {
  children: React.ReactNode; onSwipeRight?: () => void; onSwipeLeft?: () => void; rightIcon?: string; leftIcon?: string; enabled?: boolean;
}) {
  const t = useTheme();
  const x = useRef(new Animated.Value(0)).current;
  const dir = useRef(0);
  const handlers = useRef({onSwipeRight, onSwipeLeft, enabled});
  handlers.current = {onSwipeRight, onSwipeLeft, enabled};
  const [bg, setBg] = React.useState<'none' | 'right' | 'left'>('none');

  const back = () => {
    Animated.spring(x, {toValue: 0, useNativeDriver: true, bounciness: 0}).start();
    setBg('none');
  };

  const pan = useRef(
    PanResponder.create({
      onMoveShouldSetPanResponder: (_, g) =>
        handlers.current.enabled && Math.abs(g.dx) > 14 && Math.abs(g.dx) > Math.abs(g.dy) * 2,
      onPanResponderMove: (_, g) => {
        x.setValue(g.dx);
        const d = g.dx > 0 ? 1 : -1;
        if (d !== dir.current) {
          dir.current = d;
          setBg(d > 0 ? 'right' : 'left');
        }
      },
      onPanResponderRelease: (_, g) => {
        if (g.dx > 96) handlers.current.onSwipeRight?.();
        else if (g.dx < -96) handlers.current.onSwipeLeft?.();
        dir.current = 0;
        back();
      },
      onPanResponderTerminate: () => {
        dir.current = 0;
        back();
      },
    }),
  ).current;

  return (
    <View>
      {bg !== 'none' && (
        <View
          style={{
            position: 'absolute', top: 0, bottom: 0, left: 0, right: 0, paddingHorizontal: 24,
            backgroundColor: bg === 'right' ? t.green : t.primary,
            justifyContent: 'center', alignItems: bg === 'right' ? 'flex-start' : 'flex-end',
          }}>
          <Text style={{fontSize: 22}}>{bg === 'right' ? rightIcon : leftIcon}</Text>
        </View>
      )}
      <Animated.View style={{transform: [{translateX: x}], backgroundColor: t.bg}} {...pan.panHandlers}>
        {children}
      </Animated.View>
    </View>
  );
}

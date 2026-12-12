import React, {memo, useEffect, useRef, useState} from 'react';
import {AppState, LayoutChangeEvent, StyleProp, StyleSheet, View, ViewProps, ViewStyle, useWindowDimensions} from 'react-native';
import Svg, {Circle, Defs, LinearGradient, RadialGradient, Rect, Stop} from 'react-native-svg';
import {BlurView} from '@react-native-community/blur';
import {Blob, Palette, useTheme} from '../theme';

/**
 * Real blur needs a live activity when the view is created. Once the app has been in the foreground the
 * blur stays; before that (e.g. a re-render while the app starts in the background) a tinted fill is used.
 */
export function useBlurReady(): boolean {
  const [active, setActive] = useState(AppState.currentState === 'active');
  const ever = useRef(active);
  useEffect(() => {
    const sub = AppState.addEventListener('change', s => setActive(s === 'active'));
    return () => sub.remove();
  }, []);
  if (active) ever.current = true;
  return ever.current;
}

/** Real background blur of everything behind this view (Android BlurView), with a colour laid over it. */
export function Blur({tint, amount = 28, style}: {tint: string; amount?: number; style?: StyleProp<ViewStyle>}) {
  const t = useTheme();
  const ready = useBlurReady();
  if (!ready) return <View pointerEvents="none" style={[StyleSheet.absoluteFill, {backgroundColor: t.dark ? 'rgba(20,20,30,0.92)' : 'rgba(248,249,253,0.94)'}, style]} />;
  return <BlurView pointerEvents="none" style={[StyleSheet.absoluteFill, style]} blurType={t.dark ? 'dark' : 'light'} blurAmount={amount} overlayColor={tint} />;
}

/** The soft colour glows behind every screen (light or dark set from the theme). */
export const Aurora = memo(function Aurora({blobs, base}: {blobs?: Blob[]; base?: string}) {
  const t = useTheme();
  const {width, height} = useWindowDimensions();
  const list = blobs ?? t.aurora;
  const sx = width / 420;
  const sy = height / 920;
  const k = Math.max(sx, sy);
  return (
    <View pointerEvents="none" style={StyleSheet.absoluteFill}>
      <Svg width={width} height={height}>
        <Defs>
          {list.map(([, , , c, o], i) => (
            <RadialGradient key={i} id={`au${i}`} cx="50%" cy="50%" r="50%">
              <Stop offset="0" stopColor={c} stopOpacity={o ?? 0.75} />
              <Stop offset="0.45" stopColor={c} stopOpacity={(o ?? 0.75) * 0.6} />
              <Stop offset="1" stopColor={c} stopOpacity={0} />
            </RadialGradient>
          ))}
        </Defs>
        <Rect width={width} height={height} fill={base ?? t.bg} />
        {list.map(([x, y, r], i) => (
          <Circle key={i} cx={(x + r / 2) * sx} cy={(y + r / 2) * sy} r={(r / 2 + 80) * k} fill={`url(#au${i})`} />
        ))}
      </Svg>
    </View>
  );
});

/** Vertical (or diagonal) gradient that fills its parent; give the parent overflow hidden + radius. */
export const Grad = memo(function Grad({from, to, diagonal}: {from: string; to: string; diagonal?: boolean}) {
  return (
    <Svg pointerEvents="none" width="100%" height="100%" style={StyleSheet.absoluteFill}>
      <Defs>
        <LinearGradient id="g" x1="0" y1="0" x2={diagonal ? '1' : '0'} y2="1">
          <Stop offset="0" stopColor={from} />
          <Stop offset="1" stopColor={to} />
        </LinearGradient>
      </Defs>
      <Rect width="100%" height="100%" fill="url(#g)" />
    </Svg>
  );
});

/** The glass look: a light-to-clear gradient with a bright rim along the top-left edge. */
const GlassSkin = memo(function GlassSkin({t, w, h, radius, fill}: {t: Palette; w: number; h: number; radius: number; fill: boolean}) {
  const r = Math.min(radius, h / 2, w / 2);
  return (
    <Svg pointerEvents="none" width={w} height={h} style={StyleSheet.absoluteFill}>
      <Defs>
        <LinearGradient id="f" x1="0" y1="0" x2="0.55" y2="1">
          <Stop offset="0" stopColor={t.glassTop} />
          <Stop offset="1" stopColor={t.glassBottom} />
        </LinearGradient>
        <LinearGradient id="r" x1="0" y1="0" x2="0.8" y2="1">
          <Stop offset="0" stopColor={t.rim} />
          <Stop offset="0.34" stopColor={t.rimSoft} />
          <Stop offset="0.6" stopColor={t.rimSoft} stopOpacity={0.3} />
          <Stop offset="1" stopColor={t.rim} stopOpacity={0.55} />
        </LinearGradient>
      </Defs>
      {fill ? <Rect x={0} y={0} width={w} height={h} rx={r} fill="url(#f)" /> : null}
      <Rect x={0.6} y={0.6} width={Math.max(0, w - 1.2)} height={Math.max(0, h - 1.2)} rx={Math.max(0, r - 0.6)} fill="none" stroke="url(#r)" strokeWidth={1.2} />
    </Svg>
  );
});

/**
 * A glass surface. `blur` turns on real background blur: use it where detailed content scrolls behind
 * (the tab bar, headers); over the aurora alone the gradient is enough and much cheaper.
 */
export function Glass({
  children, style, radius = 24, blur, tint, fill = true, onLayout, ...rest
}: ViewProps & {children?: React.ReactNode; style?: StyleProp<ViewStyle>; radius?: number; blur?: boolean; tint?: string; fill?: boolean}) {
  const t = useTheme();
  const [size, setSize] = useState<{w: number; h: number} | null>(null);
  const layout = (e: LayoutChangeEvent) => {
    const {width, height} = e.nativeEvent.layout;
    setSize(s => (s && Math.abs(s.w - width) < 0.5 && Math.abs(s.h - height) < 0.5 ? s : {w: width, h: height}));
    onLayout?.(e);
  };
  return (
    <View {...rest} onLayout={layout} style={[{borderRadius: radius, overflow: 'hidden'}, style]}>
      {blur ? <Blur tint={tint ?? t.blurTint} /> : null}
      {size ? <GlassSkin t={t} w={size.w} h={size.h} radius={radius} fill={fill} /> : null}
      {children}
    </View>
  );
}

/** Four soft colour glows over a diagonal base: the poster look for contacts and the call screen. */
export const Mesh = memo(function Mesh({colors, w, h, lite}: {colors: string[]; w: number; h: number; lite?: boolean}) {
  const c = colors;
  const spots: [string, string, string, string, string][] = lite
    ? [['30%', '25%', '70%', '70%', c[0]], ['80%', '85%', '75%', '75%', c[2]]]
    : [
        ['18%', '18%', '55%', '45%', c[0]],
        ['88%', '22%', '50%', '55%', c[1]],
        ['75%', '85%', '65%', '55%', c[2]],
        ['15%', '90%', '60%', '60%', c[3]],
      ];
  return (
    <Svg pointerEvents="none" width={w} height={h} style={StyleSheet.absoluteFill}>
      <Defs>
        <LinearGradient id="mb" x1="0" y1="0" x2="0.6" y2="1">
          <Stop offset="0" stopColor={c[1]} />
          <Stop offset="1" stopColor={c[4]} />
        </LinearGradient>
        {spots.map(([cx, cy, rx, ry, col], i) => (
          <RadialGradient key={i} id={`m${i}`} cx={cx} cy={cy} rx={rx} ry={ry} fx={cx} fy={cy}>
            <Stop offset="0" stopColor={col} stopOpacity={1} />
            <Stop offset="1" stopColor={col} stopOpacity={0} />
          </RadialGradient>
        ))}
      </Defs>
      <Rect width={w} height={h} fill="url(#mb)" />
      {spots.map((_, i) => (
        <Rect key={i} width={w} height={h} fill={`url(#m${i})`} />
      ))}
    </Svg>
  );
});

/** A view filled with a mesh gradient (sized from its own layout). */
export function Poster({colors, style, children, lite, shade}: {colors: string[]; style?: StyleProp<ViewStyle>; children?: React.ReactNode; lite?: boolean; shade?: number}) {
  const [size, setSize] = useState<{w: number; h: number} | null>(null);
  return (
    <View
      style={[{overflow: 'hidden'}, style]}
      onLayout={e => {
        const {width, height} = e.nativeEvent.layout;
        setSize(s => (s && Math.abs(s.w - width) < 0.5 && Math.abs(s.h - height) < 0.5 ? s : {w: width, h: height}));
      }}>
      {size ? <Mesh colors={colors} w={size.w} h={size.h} lite={lite} /> : null}
      {shade ? <Grad from="rgba(0,0,0,0)" to={`rgba(0,0,0,${shade})`} /> : null}
      {children}
    </View>
  );
}

/** Soft coloured glow under a button (the green call key, the red end key). */
export const Glow = memo(function Glow({color, size, opacity = 0.55}: {color: string; size: number; opacity?: number}) {
  const s = size * 1.9;
  return (
    <View pointerEvents="none" style={{position: 'absolute', width: s, height: s, left: (size - s) / 2, top: (size - s) / 2 + size * 0.12}}>
      <Svg width={s} height={s}>
        <Defs>
          <RadialGradient id="gl" cx="50%" cy="50%" r="50%">
            <Stop offset="0.35" stopColor={color} stopOpacity={opacity} />
            <Stop offset="1" stopColor={color} stopOpacity={0} />
          </RadialGradient>
        </Defs>
        <Circle cx={s / 2} cy={s / 2} r={s / 2} fill="url(#gl)" />
      </Svg>
    </View>
  );
});

import React, {memo, useEffect, useRef, useState} from 'react';
import {Animated, Easing, Text, View} from 'react-native';
import {CallUi, Native, onNativeRaw, quiet} from '../native';
import {P, ask} from '../permissions';
import {getPref, setPref} from '../prefs';
import {elapsedSec, formatElapsed} from '../logic/format';
import {formatNumber, isBlankNumber} from '../logic/dial';
import {initialsOf} from '../logic/contactForm';
import {Icon} from '../components/Icon';
import {Glass, useLoop} from '../components/ui';

// The call screen is white: INK for text on it, ON for icons that sit on coloured buttons.
export const ON = '#FFFFFF';
export const INK = '#14141A';
export const DIM = 'rgba(20,20,26,0.62)';
/**
 * The call timer redraws only itself, not the whole call screen. `since` is the connect time in wall-clock ms;
 * each tick is scheduled for the next whole second of the call so the digits change evenly.
 */
export const Elapsed = memo(function Elapsed({since, style}: {since: number; style?: object}) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    let id: ReturnType<typeof setTimeout>;
    const tick = () => {
      const t = Date.now();
      setNow(t);
      id = setTimeout(tick, 1000 - ((((t - since) % 1000) + 1000) % 1000) + 5);
    };
    tick();
    return () => clearTimeout(id);
  }, [since]);
  return <Text style={[{color: INK, fontSize: 15, fontWeight: '600', fontVariant: ['tabular-nums']}, style]}>{formatElapsed(elapsedSec(since, now))}</Text>;
});

/**
 * The voice display: a glass pill with mirrored rounded bars that glide from cyan to violet. The bars follow the
 * real loudness measured by the phone (microphone, and the output mix where the phone allows it): loud talking
 * lifts them, a quiet voice keeps them low, silence leaves them flat. Without microphone permission (or if
 * the phone gives no reading) they fall back to a gentle design animation.
 */
export const BARS = 35;
export const STEPS = [0, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1];
const FLAT = 0.08;
export function mix(a: number[], b: number[], k: number) {
  return a.map((x, i) => Math.round(x + (b[i] - x) * k));
}
function envelopeOf(i: number) {
  const mid = (BARS - 1) / 2;
  return 1 - Math.pow(Math.abs(i - mid) / (mid + 1), 1.6); // tall in the middle, short at the edges
}
export function Waves({live, big}: {live: boolean; big?: boolean}) {
  const v = useRef(new Animated.Value(0)).current;
  const heights = useRef(Array.from({length: BARS}, () => new Animated.Value(FLAT))).current;
  const [real, setReal] = useState(false);

  // Real loudness: start the native reader while the call is live.
  useEffect(() => {
    if (!live) return;
    let off: (() => void) | null = null;
    let alive = true;
    (async () => {
      if (getPref('voice_bars') && !(await Native.hasPermission(P.RECORD_AUDIO)) && !getPref('asked_mic')) {
        setPref('asked_mic', true);
        await ask(P.RECORD_AUDIO);
      }
      if (!alive || !getPref('voice_bars') || !(await Native.startCallLevel())) return;
      off = onNativeRaw('callLevel', payload => {
        const level = Math.min(1, Math.max(0, parseFloat(payload ?? '0') || 0));
        heights.forEach((h, i) => {
          const target = Math.max(FLAT, level * (0.3 + 0.7 * envelopeOf(i)) * (0.65 + 0.35 * Math.random()));
          Animated.timing(h, {toValue: target, duration: 90, easing: Easing.out(Easing.quad), useNativeDriver: true}).start();
        });
      });
      setReal(true);
    })().catch(quiet);
    return () => {
      alive = false;
      off?.();
      Native.stopCallLevel();
      setReal(false);
      heights.forEach(h => h.setValue(FLAT));
    };
  }, [live, heights]);

  // Fallback design animation.
  useEffect(() => {
    if (!live || real) return;
    const loop = Animated.loop(Animated.timing(v, {toValue: 1, duration: 2400, easing: Easing.linear, useNativeDriver: true}));
    loop.start();
    return () => {
      loop.stop();
      v.setValue(0);
    };
  }, [live, real, v]);

  const from = [90, 220, 250];
  const to = [190, 100, 245];
  return (
    <Glass radius={30} style={{alignSelf: 'center', width: big ? '90%' : undefined, height: big ? 150 : 84, paddingHorizontal: 22, marginTop: 6, flexDirection: 'row', alignItems: 'center', justifyContent: 'center'}} pointerEvents="none">
      {Array.from({length: BARS}, (_, i) => {
        const envelope = envelopeOf(i);
        const out = STEPS.map(x => (live ? Math.max(0.1, envelope * (0.35 + 0.65 * Math.abs(Math.sin(Math.PI * (x * 2 + i / 5))))) : 0.1));
        const [r, g, bl] = mix(from, to, i / (BARS - 1));
        return (
          <Animated.View
            key={i}
            style={{
              width: 4, height: big ? 126 : 60, marginHorizontal: 2.2, borderRadius: 2, backgroundColor: `rgb(${r},${g},${bl})`,
              transform: [{scaleY: real ? heights[i] : v.interpolate({inputRange: STEPS, outputRange: out})}],
            }}
          />
        );
      })}
    </Glass>
  );
}

/** Soft rings that ripple out from the caller's picture while the phone rings. */
export function Pulse({size}: {size: number}) {
  const a = useLoop(2200);
  const b = useLoop(2200);
  const [late, setLate] = useState(false);
  useEffect(() => {
    const id = setTimeout(() => setLate(true), 1100);
    return () => clearTimeout(id);
  }, []);
  const ring = (v: Animated.Value) => (
    <Animated.View
      pointerEvents="none"
      style={{
        position: 'absolute', width: size, height: size, borderRadius: size / 2, borderWidth: 2, borderColor: 'rgba(20,20,26,0.25)',
        opacity: v.interpolate({inputRange: [0, 1], outputRange: [0.7, 0]}),
        transform: [{scale: v.interpolate({inputRange: [0, 1], outputRange: [1, 1.9]})}],
      }}
    />
  );
  return (
    <>
      {ring(a)}
      {late ? ring(b) : null}
    </>
  );
}

/** Caller picture, name, and a line under it. With the call keypad open it shows the typed digits instead. */
export function Caller({ui, line, digits, ringing}: {ui: CallUi; line: React.ReactNode; digits?: string; ringing?: boolean}) {
  const priv = isBlankNumber(ui.number);
  const title = ui.isConference ? 'Conference Call' : ui.name ?? (priv ? 'Private Number' : formatNumber(ui.number));
  const compact = digits !== undefined;
  const pic = 112;
  if (ringing && !compact) {
    return (
      <View style={{paddingTop: 30, paddingHorizontal: 26}}>
        <View style={{flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: 8, marginTop: -6}}>{line}</View>
        <Text style={{color: INK, fontSize: 50, fontWeight: '800', letterSpacing: -1.6, marginTop: 14}} numberOfLines={2} adjustsFontSizeToFit>{title}</Text>
        {ui.name && !priv && !ui.isConference ? <Text style={{color: DIM, fontSize: 16, marginTop: 4}}>{formatNumber(ui.number)}</Text> : null}
        <View style={{alignSelf: 'center', width: pic, height: pic, alignItems: 'center', justifyContent: 'center', marginTop: 64}}>
          <Pulse size={pic} />
          <Glass radius={pic / 2} style={{width: pic, height: pic, alignItems: 'center', justifyContent: 'center'}}>
            {ui.isConference || !ui.name ? (
              <Icon name={ui.isConference ? 'people' : 'person'} size={52} color={INK} />
            ) : (
              <Text style={{color: INK, fontSize: 44, fontWeight: '700'}}>{initialsOf(ui.name)}</Text>
            )}
          </Glass>
        </View>
      </View>
    );
  }
  return (
    <View style={{alignItems: 'center', paddingTop: compact ? 20 : 42, paddingHorizontal: 24}}>
      {compact ? null : (
        <View style={{width: pic, height: pic, alignItems: 'center', justifyContent: 'center', marginBottom: 18}}>
          {ringing ? <Pulse size={pic} /> : null}
          <Glass radius={pic / 2} style={{width: pic, height: pic, alignItems: 'center', justifyContent: 'center'}}>
            {ui.isConference || !ui.name ? (
              <Icon name={ui.isConference ? 'people' : 'person'} size={52} color={INK} />
            ) : (
              <Text style={{color: INK, fontSize: 44, fontWeight: '700'}}>{initialsOf(ui.name)}</Text>
            )}
          </Glass>
        </View>
      )}
      {digits ? (
        <Text style={{color: INK, fontSize: 36, fontWeight: '500', textAlign: 'center', letterSpacing: 1}} numberOfLines={1} ellipsizeMode="head" accessibilityLabel={`Typed ${digits}`}>{digits}</Text>
      ) : (
        <Text style={{color: INK, fontSize: 34, fontWeight: '800', letterSpacing: -0.8, textAlign: 'center'}} numberOfLines={2} adjustsFontSizeToFit>{title}</Text>
      )}
      {ui.name && !priv && !digits && !ui.isConference ? <Text style={{color: DIM, fontSize: 16, marginTop: 4}}>{formatNumber(ui.number)}</Text> : null}
      <View style={{marginTop: 10, alignItems: 'center'}}>{line}</View>
      {ui.heldLabel ? <Text style={{color: '#FFD54A', fontSize: 14, fontWeight: '600', marginTop: 8}}>{`On hold · ${ui.heldLabel}`}</Text> : null}
    </View>
  );
}

/** Translucent dark capsule (status, timer, route). */
export function Capsule({children, dot}: {children: React.ReactNode; dot?: string}) {
  return (
    <View style={{flexDirection: 'row', alignItems: 'center', backgroundColor: 'rgba(0,0,0,0.06)', borderRadius: 15, height: 30, paddingHorizontal: 12, marginTop: 6}}>
      {dot ? <View style={{width: 8, height: 8, borderRadius: 4, backgroundColor: dot, marginRight: 7}} /> : null}
      {children}
    </View>
  );
}
export const capText = {color: INK, fontSize: 14, fontWeight: '600' as const};

export function useSize() {
  return getPref('big_buttons') ? 82 : 70;
}

// ——— Ringing ———

/** Ends (or declines) the call; the press is logged so a failure can be traced from the activity log. */
export function endCall() {
  Native.log('ui', 'End/Decline tapped');
  Native.hangUp().catch(e => Native.log('ui', `hangUp failed: ${e instanceof Error ? e.message : e}`));
}


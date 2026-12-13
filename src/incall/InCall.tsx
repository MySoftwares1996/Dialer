import React, {memo, useEffect, useRef, useState} from 'react';
import {Animated, BackHandler, Easing, ScrollView, StatusBar, StyleSheet, Text, TextInput, View, useWindowDimensions} from 'react-native';
import {Gesture, GestureDetector, GestureHandlerRootView} from 'react-native-gesture-handler';
import {useCallState} from '../calls';
import {CALL_STATE, CallUi, EndedCall, Native, ROUTE} from '../native';
import {P, ask} from '../permissions';
import {getPref, loadPrefs, setPref} from '../prefs';
import {DARK, ForcedTheme, meshFor} from '../theme';
import {toast} from '../toast';
import {elapsedSec, formatDuration, formatElapsed} from '../logic/format';
import {formatNumber, isBlankNumber} from '../logic/dial';
import {describeNumber} from '../logic/number';
import {useSpamFlags} from '../spamFlags';
import {initialsOf} from '../logic/contactForm';
import {Icon, IconName} from '../components/Icon';
import {Tap} from '../components/Tap';
import {topInset} from '../components/insets';
import {ActionSheet, Confirm, Glass, Grad, Poster, RoundBtn, Sheet, useLoop} from '../components/ui';
import {ContactUIProvider, useContactUI} from '../contacts/ContactUI';

const QUICK_REPLIES = ["Can't talk now. I'll call you back.", "I'm on my way.", "I'm in a meeting.", 'Call me later?'];
const W = '#FFFFFF';
const DIM = 'rgba(255,255,255,0.72)';
const KEY_LETTERS: Record<string, string> = {'1': '', '2': 'ABC', '3': 'DEF', '4': 'GHI', '5': 'JKL', '6': 'MNO', '7': 'PQRS', '8': 'TUV', '9': 'WXYZ', '*': '', '0': '+', '#': ''};

/** The full-screen call UI hosted by InCallActivity (always dark, works over the lock screen). */
export default function InCallRoot() {
  return (
    <GestureHandlerRootView style={{flex: 1}}>
      <ForcedTheme.Provider value={DARK}>
        <ContactUIProvider pages={false}>
          <CallScreen />
        </ContactUIProvider>
      </ForcedTheme.Provider>
    </GestureHandlerRootView>
  );
}

function CallScreen() {
  const {ui, audio, ended, recording} = useCallState();
  const recorded = useRef(false);
  if (recording) recorded.current = true;
  useEffect(() => {
    loadPrefs();
  }, []);

  // One log line per layout change (ringing / active / ended): lets the emulator test follow the screen
  // even while the ticking call timer keeps UI-inspection tools from reading the view tree.
  const phase = ui ? (ui.state === CALL_STATE.RINGING ? 'ringing' : 'active') : ended ? 'ended' : 'none';
  useEffect(() => {
    console.log(`[call] screen=${phase}`);
    if (phase === 'ringing') recorded.current = false;
  }, [phase]);

  // Nothing left to show: let the activity go.
  useEffect(() => {
    if (!ui && !ended) {
      const id = setTimeout(() => Native.closeInCall(), 600);
      return () => clearTimeout(id);
    }
  }, [ui, ended]);

  const seed = ui ? (ui.isConference ? 'Conference' : ui.name ?? ui.number) : ended ? ended.name ?? ended.number : 'Call';
  return (
    <View style={{flex: 1, backgroundColor: DARK.bg}}>
      <StatusBar translucent backgroundColor="transparent" barStyle="light-content" />
      <Poster colors={meshFor(seed)} shade={0.55} style={StyleSheet.absoluteFill}>
        <View style={[StyleSheet.absoluteFill, {backgroundColor: 'rgba(0,0,0,0.22)'}]} />
      </Poster>
      <View style={{flex: 1, paddingTop: topInset()}}>
        {ui ? (
          ui.state === CALL_STATE.RINGING ? (
            <Ringing ui={ui} />
          ) : (
            <Active ui={ui} audioRoute={audio?.route ?? ROUTE.EARPIECE} audioMask={audio?.mask ?? 0} muted={audio?.muted ?? false} recording={recording} />
          )
        ) : ended ? (
          <Ended e={ended} recorded={recorded.current} />
        ) : null}
      </View>
    </View>
  );
}

/**
 * The call timer redraws only itself, not the whole call screen. `since` is the connect time in wall-clock ms;
 * each tick is scheduled for the next whole second of the call so the digits change evenly.
 */
const Elapsed = memo(function Elapsed({since, style}: {since: number; style?: object}) {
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
  return <Text style={[{color: W, fontSize: 15, fontWeight: '600', fontVariant: ['tabular-nums']}, style]}>{formatElapsed(elapsedSec(since, now))}</Text>;
});

/**
 * The voice display: a glass pill with mirrored rounded bars that glide from cyan to violet. The bars move
 * while the call is live and settle flat when muted. (Android does not let an app read call audio, so the
 * motion is a design, not a measurement of the voice.)
 */
const BARS = 35;
const STEPS = [0, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1];
function mix(a: number[], b: number[], k: number) {
  return a.map((x, i) => Math.round(x + (b[i] - x) * k));
}
function Waves({live, big}: {live: boolean; big?: boolean}) {
  const v = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    if (!live) return;
    const loop = Animated.loop(Animated.timing(v, {toValue: 1, duration: 2400, easing: Easing.linear, useNativeDriver: true}));
    loop.start();
    return () => {
      loop.stop();
      v.setValue(0);
    };
  }, [live, v]);
  const from = [90, 220, 250];
  const to = [190, 100, 245];
  return (
    <Glass radius={30} style={{alignSelf: 'center', width: big ? '90%' : undefined, height: big ? 150 : 84, paddingHorizontal: 22, marginTop: 6, flexDirection: 'row', alignItems: 'center', justifyContent: 'center'}} pointerEvents="none">
      {Array.from({length: BARS}, (_, i) => {
        const mid = (BARS - 1) / 2;
        const envelope = 1 - Math.pow(Math.abs(i - mid) / (mid + 1), 1.6); // tall in the middle, short at the edges
        const out = STEPS.map(x => (live ? Math.max(0.1, envelope * (0.35 + 0.65 * Math.abs(Math.sin(Math.PI * (x * 2 + i / 5))))) : 0.1));
        const [r, g, bl] = mix(from, to, i / (BARS - 1));
        return (
          <Animated.View
            key={i}
            style={{
              width: 4, height: big ? 126 : 60, marginHorizontal: 2.2, borderRadius: 2, backgroundColor: `rgb(${r},${g},${bl})`,
              transform: [{scaleY: v.interpolate({inputRange: STEPS, outputRange: out})}],
            }}
          />
        );
      })}
    </Glass>
  );
}

/** Soft rings that ripple out from the caller's picture while the phone rings. */
function Pulse({size}: {size: number}) {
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
        position: 'absolute', width: size, height: size, borderRadius: size / 2, borderWidth: 2, borderColor: 'rgba(255,255,255,0.55)',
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
function Caller({ui, line, digits, ringing}: {ui: CallUi; line: React.ReactNode; digits?: string; ringing?: boolean}) {
  const priv = isBlankNumber(ui.number);
  const title = ui.isConference ? 'Conference Call' : ui.name ?? (priv ? 'Private Number' : formatNumber(ui.number));
  const compact = digits !== undefined;
  const pic = 112;
  if (ringing && !compact) {
    return (
      <View style={{paddingTop: 30, paddingHorizontal: 26}}>
        <View style={{flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: 8, marginTop: -6}}>{line}</View>
        <Text style={{color: W, fontSize: 50, fontWeight: '800', letterSpacing: -1.6, marginTop: 14}} numberOfLines={2} adjustsFontSizeToFit>{title}</Text>
        {ui.name && !priv && !ui.isConference ? <Text style={{color: DIM, fontSize: 16, marginTop: 4}}>{formatNumber(ui.number)}</Text> : null}
        <View style={{alignSelf: 'center', width: pic, height: pic, alignItems: 'center', justifyContent: 'center', marginTop: 64}}>
          <Pulse size={pic} />
          <Glass radius={pic / 2} style={{width: pic, height: pic, alignItems: 'center', justifyContent: 'center'}}>
            {ui.isConference || !ui.name ? (
              <Icon name={ui.isConference ? 'people' : 'person'} size={52} color={W} />
            ) : (
              <Text style={{color: W, fontSize: 44, fontWeight: '700'}}>{initialsOf(ui.name)}</Text>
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
              <Icon name={ui.isConference ? 'people' : 'person'} size={52} color={W} />
            ) : (
              <Text style={{color: W, fontSize: 44, fontWeight: '700'}}>{initialsOf(ui.name)}</Text>
            )}
          </Glass>
        </View>
      )}
      {digits ? (
        <Text style={{color: W, fontSize: 36, fontWeight: '500', textAlign: 'center', letterSpacing: 1}} numberOfLines={1} ellipsizeMode="head" accessibilityLabel={`Typed ${digits}`}>{digits}</Text>
      ) : (
        <Text style={{color: W, fontSize: 34, fontWeight: '800', letterSpacing: -0.8, textAlign: 'center'}} numberOfLines={2} adjustsFontSizeToFit>{title}</Text>
      )}
      {ui.name && !priv && !digits && !ui.isConference ? <Text style={{color: DIM, fontSize: 16, marginTop: 4}}>{formatNumber(ui.number)}</Text> : null}
      <View style={{marginTop: 10, alignItems: 'center'}}>{line}</View>
      {ui.heldLabel ? <Text style={{color: '#FFD54A', fontSize: 14, fontWeight: '600', marginTop: 8}}>{`On hold · ${ui.heldLabel}`}</Text> : null}
    </View>
  );
}

/** Translucent dark capsule (status, timer, route). */
function Capsule({children, dot}: {children: React.ReactNode; dot?: string}) {
  return (
    <View style={{flexDirection: 'row', alignItems: 'center', backgroundColor: 'rgba(0,0,0,0.28)', borderRadius: 15, height: 30, paddingHorizontal: 12, marginTop: 6}}>
      {dot ? <View style={{width: 8, height: 8, borderRadius: 4, backgroundColor: dot, marginRight: 7}} /> : null}
      {children}
    </View>
  );
}
const capText = {color: W, fontSize: 14, fontWeight: '600' as const};

function useSize() {
  return getPref('big_buttons') ? 82 : 70;
}

// ——— Ringing ———

/** Ends (or declines) the call; the press is logged so a failure can be traced from the activity log. */
function endCall() {
  Native.vibrate();
  Native.log('ui', 'End/Decline tapped');
  Native.hangUp().catch(e => Native.log('ui', `hangUp failed: ${e instanceof Error ? e.message : e}`));
}

function Ringing({ui}: {ui: CallUi}) {
  const size = useSize() + 4;
  const [locked, setLocked] = useState(false);
  const [reply, setReply] = useState(false);
  const [remind, setRemind] = useState(false);
  const [custom, setCustom] = useState('');
  const has = !isBlankNumber(ui.number);
  const region = has && !ui.name ? describeNumber(ui.number) : null;
  const isSpam = useSpamFlags(has && !ui.name ? [ui.number] : []);
  const promo = has && !ui.name && isSpam(ui.number);

  useEffect(() => {
    Native.isLocked().then(setLocked).catch(() => {});
  }, []);

  const send = async (text: string) => {
    if (!(await Native.hasPermission(P.SEND_SMS)) && !(await ask(P.SEND_SMS))) {
      toast('SMS permission denied — the call was declined without a message.');
      endCall();
      return;
    }
    Native.rejectWithMessage(text).catch(() => {});
  };
  const later = (minutes: number) => {
    Native.remindLater(ui.number, ui.name, minutes)
      .then(() => toast(minutes >= 60 ? 'Reminder set for 1 hour' : `Reminder set for ${minutes} minutes`))
      .catch(() => toast("Couldn't set a reminder."));
    endCall();
  };

  const small = (icon: IconName, label: string, onPress: () => void, red?: boolean) => (
    <Tap onPress={onPress} accessibilityRole="button" accessibilityLabel={label} scaleTo={0.92} style={{alignItems: 'center', width: 96}}>
      <View style={{width: 50, height: 50, borderRadius: 25, backgroundColor: red ? 'rgba(255,59,48,0.9)' : 'rgba(255,255,255,0.18)', alignItems: 'center', justifyContent: 'center'}}>
        <Icon name={icon} size={22} color={W} />
      </View>
      <Text style={{color: W, fontSize: 13, fontWeight: '500', marginTop: 6}}>{label}</Text>
    </Tap>
  );

  return (
    <View style={{flex: 1, justifyContent: 'space-between'}}>
      <Caller
        ui={ui}
        ringing
        line={
          <>
            <Text style={{color: DIM, fontSize: 16}}>{ui.simLabel ? `Incoming call · ${ui.simLabel}` : 'Incoming call'}</Text>
            {promo ? (
              <Capsule dot={DARK.orange}>
                <Text style={capText}>Suspected spam</Text>
              </Capsule>
            ) : null}
            {region && region.kind !== 'unknown' ? (
              <Capsule>
                <Text style={capText}>{`${region.flag ? region.flag + '  ' : ''}${region.label}`}</Text>
              </Capsule>
            ) : null}
          </>
        }
      />
      <View style={{paddingBottom: 44}}>
        <View style={{flexDirection: 'row', justifyContent: 'center', marginBottom: 34}}>
          {small('clock', 'Remind Me', () => setRemind(true))}
          {has ? small('messageFill', 'Message', () => setReply(true)) : null}
          {locked ? small('endFill', 'Decline', () => endCall(), true) : null}
        </View>
        {locked ? (
          <SlideToAnswer onDone={() => Native.answer().catch(() => {})} />
        ) : (
          <View style={{flexDirection: 'row', justifyContent: 'space-evenly'}}>
            <RoundBtn icon="endFill" label="Decline" tone="red" glow size={size} iconColor={W} captionColor={W} onPress={() => endCall()} />
            <RoundBtn icon="phoneFill" label="Accept" tone="green" glow size={size} iconColor={W} captionColor={W} onPress={() => Native.answer().catch(() => {})} />
          </View>
        )}
      </View>

      <ActionSheet
        visible={remind}
        onClose={() => setRemind(false)}
        title="Remind me to call back"
        message="The call is declined and you get a notification later."
        actions={[
          {label: 'In 15 minutes', icon: 'clock', onPress: () => later(15)},
          {label: 'In 1 hour', icon: 'clock', onPress: () => later(60)},
        ]}
      />
      <Sheet visible={reply} onClose={() => setReply(false)} title="Reply with message">
        {QUICK_REPLIES.map(q => (
          <Tap key={q} onPress={() => { setReply(false); send(q); }} accessibilityRole="button" scaleTo={0.98} style={{marginBottom: 8}}>
            <Glass radius={18} style={{paddingHorizontal: 16, paddingVertical: 14}}>
              <Text style={{color: DARK.text, fontSize: 16}}>{q}</Text>
            </Glass>
          </Tap>
        ))}
        <Glass radius={18} style={{flexDirection: 'row', alignItems: 'center', paddingLeft: 14}}>
          <TextInput value={custom} onChangeText={setCustom} placeholder="Write your own…" placeholderTextColor={DARK.sub} style={{flex: 1, color: DARK.text, fontSize: 16, paddingVertical: 12}} />
          <Tap
            disabled={!custom.trim()}
            onPress={() => { const m = custom.trim(); setReply(false); send(m); }}
            accessibilityRole="button"
            accessibilityLabel="Send"
            style={{width: 38, height: 38, borderRadius: 19, margin: 6, backgroundColor: DARK.primary, alignItems: 'center', justifyContent: 'center', opacity: custom.trim() ? 1 : 0.4}}>
            <Icon name="chevronUp" size={20} color={W} strokeWidth={2.6} />
          </Tap>
        </Glass>
      </Sheet>
    </View>
  );
}

/** Lock-screen answer: drag the green knob across the glass track (an accidental touch in a pocket won't answer). */
function SlideToAnswer({onDone}: {onDone: () => void}) {
  const {width} = useWindowDimensions();
  const track = Math.min(340, width - 48);
  const knob = 64;
  const max = track - knob - 8;
  const x = useRef(new Animated.Value(0)).current;
  const done = useRef(false);
  const shimmer = useLoop(2400);
  const pan = Gesture.Pan()
    .runOnJS(true)
    .activeOffsetX([-8, 8])
    .onUpdate(e => {
      if (!done.current) x.setValue(Math.max(0, Math.min(max, e.translationX)));
    })
    .onEnd(e => {
      if (e.translationX > max * 0.82 && !done.current) {
        done.current = true;
        Animated.timing(x, {toValue: max, duration: 120, useNativeDriver: true}).start(onDone);
      } else {
        Animated.spring(x, {toValue: 0, useNativeDriver: true, bounciness: 8}).start();
      }
    });
  return (
    <View style={{alignSelf: 'center', width: track, height: knob + 8, borderRadius: (knob + 8) / 2, backgroundColor: 'rgba(255,255,255,0.16)', borderWidth: 1, borderColor: 'rgba(255,255,255,0.25)', justifyContent: 'center'}}>
      <Animated.Text
        style={{
          position: 'absolute', left: knob + 16, right: 16, textAlign: 'center', color: W, fontSize: 18, fontWeight: '500',
          opacity: Animated.multiply(
            x.interpolate({inputRange: [0, max * 0.6], outputRange: [1, 0], extrapolate: 'clamp'}),
            shimmer.interpolate({inputRange: [0, 0.5, 1], outputRange: [0.55, 1, 0.55]}),
          ),
        }}>
        slide to answer
      </Animated.Text>
      <GestureDetector gesture={pan}>
        <Animated.View
          accessible
          accessibilityRole="button"
          accessibilityLabel="Answer"
          accessibilityHint="Slide right to answer, or double-tap"
          onAccessibilityTap={onDone}
          style={{width: knob, height: knob, borderRadius: knob / 2, marginLeft: 4, overflow: 'hidden', alignItems: 'center', justifyContent: 'center', transform: [{translateX: x}]}}>
          <Grad from="#4BE07A" to={DARK.greenDeep} />
          <Icon name="phoneFill" size={28} color={W} />
        </Animated.View>
      </GestureDetector>
    </View>
  );
}

// ——— Active ———

function routeName(r: number) {
  return r === ROUTE.SPEAKER ? 'Speaker' : r === ROUTE.BLUETOOTH ? 'Bluetooth' : r === ROUTE.WIRED ? 'Headphones' : 'Phone';
}
function routeIcon(r: number): IconName {
  return r === ROUTE.BLUETOOTH ? 'bluetooth' : r === ROUTE.WIRED ? 'headset' : 'speaker';
}

function Active({ui, audioRoute, audioMask, muted, recording}: {ui: CallUi; audioRoute: number; audioMask: number; muted: boolean; recording: boolean}) {
  const size = useSize();
  const {width, height} = useWindowDimensions();
  const landscape = width > height;
  const [pad, setPad] = useState(false);
  const [digits, setDigits] = useState('');
  const [routes, setRoutes] = useState(false);
  const [consent, setConsent] = useState(false);
  const [people, setPeople] = useState(false);

  // Android Back hides the call keypad first, like the Hide button.
  useEffect(() => {
    if (!pad) return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      setPad(false);
      return true;
    });
    return () => sub.remove();
  }, [pad]);

  const active = ui.state === CALL_STATE.ACTIVE;
  const hasExtraRoutes = (audioMask & (ROUTE.BLUETOOTH | ROUTE.WIRED)) !== 0;
  const line =
    ui.state === CALL_STATE.DIALING || ui.state === CALL_STATE.CONNECTING ? (
      <Text style={{color: DIM, fontSize: 16}}>Calling…</Text>
    ) : ui.state === CALL_STATE.HOLDING ? (
      <Capsule dot="#FFD54A"><Text style={capText}>On Hold</Text></Capsule>
    ) : ui.state === CALL_STATE.DISCONNECTING || ui.state === CALL_STATE.DISCONNECTED ? (
      <Text style={{color: DIM, fontSize: 16}}>Ending…</Text>
    ) : (
      <View style={{flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center', gap: 6}}>
        <Capsule dot={DARK.green}>{ui.connectTimeMs > 0 ? <Elapsed since={ui.connectTimeMs} style={capText} /> : <Text style={capText}>Connected</Text>}</Capsule>
        {recording ? <Capsule dot={DARK.red}><Text style={capText}>Recording</Text></Capsule> : null}
        {audioRoute !== ROUTE.EARPIECE ? (
          <Capsule>
            <Icon name={routeIcon(audioRoute)} size={14} color={W} />
            <Text style={[capText, {marginLeft: 6}]}>{routeName(audioRoute)}</Text>
          </Capsule>
        ) : null}
        {ui.simLabel ? <Capsule><Text style={capText}>{ui.simLabel}</Text></Capsule> : null}
      </View>
    );

  const recStart = useRef(Date.now());
  useEffect(() => {
    if (recording) recStart.current = Date.now();
  }, [recording]);

  // Buttons answer at once; the phone's confirmation (which can take a moment) replaces the guess.
  const [optSpeaker, setOptSpeaker] = useState<boolean | null>(null);
  const [optMuted, setOptMuted] = useState<boolean | null>(null);
  useEffect(() => setOptSpeaker(null), [audioRoute]);
  useEffect(() => setOptMuted(null), [muted]);
  // If the phone refuses a change (nothing arrives), show the real state again after a moment.
  useEffect(() => {
    if (optSpeaker === null) return;
    const id = setTimeout(() => setOptSpeaker(null), 1800);
    return () => clearTimeout(id);
  }, [optSpeaker]);
  useEffect(() => {
    if (optMuted === null) return;
    const id = setTimeout(() => setOptMuted(null), 1800);
    return () => clearTimeout(id);
  }, [optMuted]);
  const speakerOn = optSpeaker ?? audioRoute === ROUTE.SPEAKER;
  const mutedOn = optMuted ?? muted;
  const speaker = () => {
    if (hasExtraRoutes) return setRoutes(true);
    setOptSpeaker(!speakerOn);
    Native.setRoute(speakerOn ? ROUTE.EARPIECE : ROUTE.SPEAKER).catch(() => setOptSpeaker(null));
  };
  const toggleMute = () => {
    setOptMuted(!mutedOn);
    Native.setMuted(!mutedOn).catch(() => setOptMuted(null));
  };
  const startRec = async () => {
    if (!(await Native.hasPermission(P.RECORD_AUDIO)) && !(await ask(P.RECORD_AUDIO))) {
      toast('Microphone permission is needed to record.');
      return;
    }
    // Files are named after the number so they can be found from the contact later (names change).
    const ok = await Native.startRecording(isBlankNumber(ui.number) ? 'Private' : ui.number).catch(() => false);
    if (!ok) toast("This phone doesn't allow call recording.");
  };
  const record = () => {
    if (recording) return Native.stopRecording().catch(() => {});
    if (getPref('ask_record') || !getPref('consent')) setConsent(true);
    else startRec();
  };

  const btn = (icon: IconName, label: string, onPress: () => void, opts: {on?: boolean; disabled?: boolean} = {}) => (
    <View style={{width: size + 30, alignItems: 'center', marginVertical: 10}}>
      <RoundBtn icon={icon} label={label} size={size} tone="dark" active={opts.on} disabled={opts.disabled} captionColor={W} onPress={onPress} />
    </View>
  );
  const [noteOpen, setNoteOpen] = useState(false);
  const [noteText, setNoteText] = useState('');
  const noteKey = useRef(`note:${isBlankNumber(ui.number) ? 'private' : ui.number}:${Date.now()}`).current;
  const noteRef = useRef('');
  noteRef.current = noteText;
  const saveNote = () => {
    if (noteRef.current.trim()) Native.setString(noteKey, noteRef.current.trim().slice(0, 500)).catch(() => {});
  };
  useEffect(() => saveNote, []); // eslint-disable-line react-hooks/exhaustive-deps -- saves what was typed if the call ends first
  const controls = (
    <View style={{flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center', maxWidth: (size + 30) * 3}}>
      {btn(routeIcon(audioRoute), hasExtraRoutes ? 'Audio' : 'Speaker', speaker, {on: speakerOn})}
      {btn(mutedOn ? 'micOff' : 'mic', 'Mute', toggleMute, {on: mutedOn})}
      {btn('keypad', 'Keypad', () => setPad(true))}
      {btn('plus', 'Add call', () => Native.openKeypad().catch(() => {}), {disabled: !active})}
      {ui.canMerge
        ? btn('merge', 'Merge', () => Native.merge().catch(() => {}))
        : ui.callCount > 1
          ? btn('swap', 'Swap', () => Native.swap().catch(() => {}))
          : btn('pause', ui.state === CALL_STATE.HOLDING ? 'Resume' : 'Hold', () => Native.toggleHold().catch(() => {}), {on: ui.state === CALL_STATE.HOLDING, disabled: !ui.canHold})}
      {ui.isConference ? btn('people', 'People', () => setPeople(true)) : btn('note', 'Notes', () => setNoteOpen(true))}
    </View>
  );
  const recordPill = (
    <Tap onPress={record} disabled={!active} accessibilityRole="button" accessibilityLabel={recording ? 'Stop recording' : 'Record this call'} style={{opacity: active ? 1 : 0.4}}>
      <View style={{flexDirection: 'row', alignItems: 'center', backgroundColor: recording ? 'rgba(255,59,48,0.25)' : 'rgba(255,255,255,0.12)', borderRadius: 16, height: 32, paddingHorizontal: 14}}>
        <View style={{width: 8, height: 8, borderRadius: 4, backgroundColor: DARK.red, marginRight: 8}} />
        {recording ? (
          <Text style={{color: W, fontSize: 13.5, fontWeight: '600'}}>Recording · <Elapsed since={recStart.current} style={{fontSize: 13.5}} /></Text>
        ) : (
          <Text style={{color: W, fontSize: 13.5, fontWeight: '600'}}>Record</Text>
        )}
      </View>
    </Tap>
  );

  const keySize = size + 2;
  const keypad = (
    <View style={{alignItems: 'center', marginBottom: 8}}>
      {[['1', '2', '3'], ['4', '5', '6'], ['7', '8', '9'], ['*', '0', '#']].map(r => (
        <View key={r[0]} style={{flexDirection: 'row'}}>
          {r.map(d => (
            <Tap
              key={d}
              accessibilityRole="button"
              accessibilityLabel={d}
              scaleTo={0.88}
              onPress={() => {
                setDigits(x => x + d);
                Native.sendDtmf(d).catch(() => {});
              }}
              style={{margin: 8}}>
              <View style={{width: keySize, height: keySize, borderRadius: keySize / 2, backgroundColor: 'rgba(255,255,255,0.16)', alignItems: 'center', justifyContent: 'center'}}>
                <Text style={{color: W, fontSize: keySize * 0.42, lineHeight: keySize * 0.5}}>{d}</Text>
                <Text style={{color: DIM, fontSize: 9.5, fontWeight: '700', letterSpacing: 1.8, height: 12}}>{KEY_LETTERS[d]}</Text>
              </View>
            </Tap>
          ))}
        </View>
      ))}
    </View>
  );
  const end = <RoundBtn icon="endFill" label="End" tone="red" glow caption={false} size={size + 4} iconColor={W} onPress={() => endCall()} />;

  const compact = !pad && !landscape;
  const title = ui.isConference ? 'Conference Call' : ui.name ?? (isBlankNumber(ui.number) ? 'Private Number' : formatNumber(ui.number));
  return (
    <View style={{flex: 1, flexDirection: landscape ? 'row' : 'column', justifyContent: 'space-between'}}>
      <View style={{flex: landscape ? 1 : undefined}}>
        {compact ? (
          <View style={{paddingHorizontal: 22, paddingTop: 14}}>
            <View style={{flexDirection: 'row', alignItems: 'center'}}>
              <Glass radius={30} style={{width: 60, height: 60, alignItems: 'center', justifyContent: 'center'}}>
                {ui.isConference || !ui.name ? <Icon name={ui.isConference ? 'people' : 'person'} size={28} color={W} /> : <Text style={{color: W, fontSize: 24, fontWeight: '700'}}>{initialsOf(ui.name)}</Text>}
              </Glass>
              <View style={{flex: 1, marginLeft: 14}}>
                <Text style={{color: W, fontSize: 32, fontWeight: '800', letterSpacing: -1}} numberOfLines={1} adjustsFontSizeToFit>{title}</Text>
                {ui.name && !isBlankNumber(ui.number) && !ui.isConference ? <Text style={{color: DIM, fontSize: 14.5}}>{formatNumber(ui.number)}</Text> : null}
              </View>
            </View>
            <View style={{flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginTop: 12}}>{line}</View>
            {ui.heldLabel ? <Text style={{color: '#FFD54A', fontSize: 14, fontWeight: '600', marginTop: 8}}>{`On hold · ${ui.heldLabel}`}</Text> : null}
          </View>
        ) : (
          <Caller ui={ui} line={line} digits={pad ? digits : undefined} />
        )}
      </View>
      {compact ? (
        <View style={{flex: 1, justifyContent: 'center'}}>
          <Waves live={!mutedOn} big />
        </View>
      ) : null}
      <View style={{alignItems: 'center', paddingBottom: 30, flex: landscape ? 1 : undefined, justifyContent: 'center'}}>
        {pad ? keypad : (
          <>
            {landscape ? <Waves live={!mutedOn} /> : null}
            <Glass radius={34} style={{paddingVertical: 12, paddingHorizontal: 8, marginTop: 10, marginBottom: 18, alignItems: 'center'}}>
              <View style={{width: 38, height: 4, borderRadius: 2, backgroundColor: 'rgba(255,255,255,0.28)', marginBottom: 10}} />
              {recordPill}
              {controls}
            </Glass>
          </>
        )}
        {pad ? (
          // iOS-style bottom row: End call in the middle, Hide on the right to get back to the call buttons.
          <View style={{flexDirection: 'row', alignItems: 'center', justifyContent: 'center', alignSelf: 'stretch'}}>
            <View style={{flex: 1}} />
            {end}
            <View style={{flex: 1, alignItems: 'center'}}>
              <Tap accessibilityRole="button" accessibilityLabel="Hide keypad" onPress={() => setPad(false)} hitSlop={16} style={{paddingVertical: 14, paddingHorizontal: 18}}>
                <Text style={{color: W, fontSize: 17, fontWeight: '600'}}>Hide</Text>
              </Tap>
            </View>
          </View>
        ) : (
          end
        )}
      </View>

      <Sheet visible={noteOpen} onClose={() => { saveNote(); setNoteOpen(false); }} title="Call note" scroll={false}>
        <TextInput
          value={noteText}
          onChangeText={setNoteText}
          placeholder="Write a note about this call…"
          placeholderTextColor={DIM}
          multiline
          maxLength={500}
          autoFocus
          style={{color: W, fontSize: 16, minHeight: 110, textAlignVertical: 'top', padding: 16}}
        />
      </Sheet>

      <ActionSheet
        visible={routes}
        onClose={() => setRoutes(false)}
        title="Audio"
        actions={[ROUTE.EARPIECE, ROUTE.SPEAKER, ROUTE.BLUETOOTH, ROUTE.WIRED]
          .filter(r => r === ROUTE.SPEAKER || r === ROUTE.EARPIECE || (audioMask & r) !== 0)
          .map(r => ({label: routeName(r), icon: r === ROUTE.EARPIECE ? 'phoneFill' : routeIcon(r), checked: r === audioRoute, onPress: () => Native.setRoute(r).catch(() => {})}))}
      />
      <Confirm
        visible={consent}
        title="Record this call?"
        message="Recording laws differ by country. Tell the other person you are recording. Some phones record only your side."
        confirm="Record"
        onCancel={() => setConsent(false)}
        onConfirm={() => {
          setPref('consent', true);
          startRec();
        }}
      />
      <Sheet visible={people} onClose={() => setPeople(false)} title="Conference">
        {ui.participants.map(p => (
          <View key={p.key} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 10}}>
            <Text style={{color: DARK.text, flex: 1, fontSize: 16}} numberOfLines={1}>{p.label ?? 'Participant'}</Text>
            {p.canSplit ? <Tap onPress={() => Native.splitParticipant(p.key).catch(() => {})} style={{padding: 8}}><Text style={{color: DARK.primary, fontSize: 15, fontWeight: '600'}}>Private</Text></Tap> : null}
            {p.canDrop ? <Tap onPress={() => Native.dropParticipant(p.key).catch(() => {})} style={{padding: 8}}><Text style={{color: DARK.red, fontSize: 15, fontWeight: '600'}}>Remove</Text></Tap> : null}
          </View>
        ))}
        <Tap onPress={() => { setPeople(false); endCall(); }} style={{paddingVertical: 14}}>
          <Text style={{color: DARK.red, fontSize: 16, fontWeight: '600'}}>End Call for Everyone</Text>
        </Tap>
      </Sheet>
    </View>
  );
}

// ——— Ended ———

function Ended({e, recorded}: {e: EndedCall; recorded: boolean}) {
  const contactUI = useContactUI();
  const [left, setLeft] = useState(6);
  const [held, setHeld] = useState(false);
  const [locked, setLocked] = useState(true);
  const [file, setFile] = useState<string | null>(null);
  const has = !isBlankNumber(e.number);
  const title = e.name ?? (has ? formatNumber(e.number) : 'Private Number');

  const close = () => {
    Native.clearEnded().catch(() => {});
    Native.closeInCall().catch(() => {});
  };
  useEffect(() => {
    Native.isLocked().then(setLocked).catch(() => setLocked(true));
    if (recorded) {
      Native.recordings()
        .then(list => setFile(list.length ? list.reduce((a, b) => (b.modified > a.modified ? b : a)).name : null))
        .catch(() => {});
    }
  }, [recorded]);
  // Counts down and closes itself unless you touch the screen.
  useEffect(() => {
    if (held) return;
    if (left <= 0) {
      close();
      return;
    }
    const id = setTimeout(() => setLeft(l => l - 1), 1000);
    return () => clearTimeout(id);
  }, [left, held]);
  const hold = () => setHeld(true);
  const fade = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    Animated.timing(fade, {toValue: 1, duration: 260, easing: Easing.out(Easing.quad), useNativeDriver: true}).start();
  }, [fade]);

  const buttons: {icon: IconName; label: string; tone: 'green' | 'dark'; onPress: () => void}[] = [];
  if (has) {
    buttons.push({icon: 'phoneFill', label: 'Call Back', tone: 'green', onPress: () => { Native.clearEnded().catch(() => {}); Native.placeCall(e.number, e.simId).catch(() => {}); }});
    buttons.push({icon: 'messageFill', label: 'Message', tone: 'dark', onPress: () => Native.sendSms(e.number).catch(() => {})});
    if (!e.name && !locked) buttons.push({icon: 'userPlus', label: 'Add', tone: 'dark', onPress: () => contactUI.offerAdd(e.number)});
    if (!e.name && !locked) {
      buttons.push({
        icon: 'block', label: 'Report Spam', tone: 'dark',
        onPress: async () => toast((await Native.block(e.number).catch(() => false)) ? 'Reported and blocked' : "Couldn't block. Make Dialer your phone app first."),
      });
    }
  }
  buttons.push({icon: 'close', label: 'Close', tone: 'dark', onPress: close});

  const [note, setNote] = useState('');
  const endedAt = useRef(Date.now()).current;
  const saveNote = () => {
    if (note.trim()) Native.setString(`note:${has ? e.number : 'private'}:${endedAt}`, note.trim().slice(0, 500)).catch(() => {});
  };
  const stat = (value: string, label: string) => (
    <View style={{flex: 1, alignItems: 'center', backgroundColor: 'rgba(255,255,255,0.12)', borderRadius: 16, paddingVertical: 12, marginHorizontal: 4}}>
      <Text style={{color: W, fontSize: 18, fontWeight: '800'}}>{value}</Text>
      <Text style={{color: DIM, fontSize: 12, marginTop: 2}}>{label}</Text>
    </View>
  );

  return (
    <Animated.View style={{flex: 1, opacity: fade}} onTouchStart={hold}>
      <ScrollView contentContainerStyle={{flexGrow: 1, justifyContent: 'center', padding: 20}} keyboardShouldPersistTaps="handled">
        <Glass radius={30} style={{padding: 18}}>
          <View style={{alignItems: 'center'}}>
            <Glass radius={32} style={{width: 64, height: 64, alignItems: 'center', justifyContent: 'center'}}>
              {e.name ? <Text style={{color: W, fontSize: 26, fontWeight: '700'}}>{initialsOf(e.name)}</Text> : <Icon name="person" size={30} color={W} />}
            </Glass>
            <Text style={{color: DIM, fontSize: 14, marginTop: 10}}>Call ended</Text>
            <Text style={{color: W, fontSize: 28, fontWeight: '800', letterSpacing: -0.6, marginTop: 2, textAlign: 'center'}} numberOfLines={2}>{title}</Text>
          </View>
          <View style={{flexDirection: 'row', marginTop: 16, marginHorizontal: -4}}>
            {stat(e.durationSec > 0 ? formatDuration(e.durationSec) : '0s', 'Duration')}
            {stat(new Date(endedAt).toLocaleTimeString(undefined, {hour: 'numeric', minute: '2-digit'}), 'Ended')}
          </View>

          {recorded ? (
            <View style={{flexDirection: 'row', alignItems: 'center', backgroundColor: 'rgba(255,255,255,0.12)', borderRadius: 18, padding: 10, marginTop: 12}}>
              <View style={{width: 38, height: 38, borderRadius: 19, backgroundColor: DARK.red, alignItems: 'center', justifyContent: 'center'}}>
                <Icon name="record" size={18} color={W} />
              </View>
              <View style={{flex: 1, marginLeft: 12}}>
                <Text style={{color: W, fontSize: 15.5, fontWeight: '700'}}>Recording saved</Text>
                <Text style={{color: DIM, fontSize: 12.5}}>Settings › Recordings</Text>
              </View>
              {file && !locked ? (
                <Tap onPress={() => { hold(); Native.openRecording(file, false).catch(() => {}); }} accessibilityRole="button" accessibilityLabel="Play recording" style={{width: 38, height: 38, borderRadius: 19, backgroundColor: 'rgba(255,255,255,0.2)', alignItems: 'center', justifyContent: 'center'}}>
                  <Icon name="play" size={17} color={W} />
                </Tap>
              ) : null}
            </View>
          ) : null}

          <View style={{flexDirection: 'row', alignItems: 'center', backgroundColor: 'rgba(255,255,255,0.12)', borderRadius: 16, paddingHorizontal: 12, marginTop: 12}}>
            <Icon name="note" size={18} color={DIM} />
            <TextInput
              value={note}
              onChangeText={setNote}
              onFocus={hold}
              onBlur={saveNote}
              onSubmitEditing={saveNote}
              placeholder="Add a note about this call…"
              placeholderTextColor={DIM}
              maxLength={500}
              returnKeyType="done"
              style={{flex: 1, color: W, fontSize: 15, paddingVertical: 12, paddingHorizontal: 10}}
            />
          </View>

        <View style={{flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center', marginTop: 34, columnGap: 14, rowGap: 22}}>
          {buttons.map(b => (
            <RoundBtn key={b.label} icon={b.icon} label={b.label} tone={b.tone} glow={b.tone === 'green'} size={58} iconColor={W} captionColor={W} onPress={() => { hold(); b.onPress(); }} />
          ))}
        </View>
        </Glass>
        {!held ? <Text style={{color: DIM, fontSize: 13, textAlign: 'center', marginTop: 26}}>{`Closing in ${left}s · tap to keep open`}</Text> : null}
      </ScrollView>
    </Animated.View>
  );
}

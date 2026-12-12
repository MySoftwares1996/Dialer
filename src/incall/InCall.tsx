import React, {memo, useEffect, useRef, useState} from 'react';
import {Modal, Pressable, ScrollView, StatusBar, Text, TextInput, View, useWindowDimensions} from 'react-native';
import {useCallState} from '../calls';
import {CALL_STATE, CallUi, EndedCall, Native, ROUTE} from '../native';
import {P, ask} from '../permissions';
import {getPref, loadPrefs, setPref} from '../prefs';
import {BLACK} from '../theme';
import {toast} from '../toast';
import {formatDuration, formatElapsed} from '../logic/format';
import {formatNumber, isBlankNumber} from '../logic/dial';
import {Icon, IconName} from '../components/Icon';
import {Tap} from '../components/Tap';

const QUICK_REPLIES = ["Can't talk now. I'll call you back.", "I'm on my way.", "I'm in a meeting.", 'Call me later?'];

/** The full-screen call UI hosted by InCallActivity (black theme, works over the lock screen). */
export default function InCallRoot() {
  const {ui, audio, ended, recording} = useCallState();
  useEffect(() => {
    loadPrefs();
  }, []);

  // One log line per layout change (ringing / active / ended): lets the emulator test follow the screen
  // even while the ticking call timer keeps UI-inspection tools from reading the view tree.
  const phase = ui ? (ui.state === CALL_STATE.RINGING ? 'ringing' : 'active') : ended ? 'ended' : 'none';
  useEffect(() => {
    console.log(`[call] screen=${phase}`);
  }, [phase]);

  // Nothing left to show: let the activity go.
  useEffect(() => {
    if (!ui && !ended) {
      const id = setTimeout(() => Native.closeInCall(), 600);
      return () => clearTimeout(id);
    }
  }, [ui, ended]);

  return (
    <View style={{flex: 1, backgroundColor: BLACK.bg}}>
      <StatusBar barStyle="light-content" backgroundColor={BLACK.bg} />
      {ui ? (
        ui.state === CALL_STATE.RINGING ? <Ringing ui={ui} /> : <Active ui={ui} audioRoute={audio?.route ?? ROUTE.EARPIECE} audioMask={audio?.mask ?? 0} muted={audio?.muted ?? false} recording={recording} />
      ) : ended ? (
        <Ended e={ended} />
      ) : null}
    </View>
  );
}

const W = '#FFFFFF';

/** The call timer redraws only itself once a second, not the whole call screen. */
const Elapsed = memo(function Elapsed({since}: {since: number}) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(id);
  }, []);
  return <Text style={{color: BLACK.dim, fontSize: 16, marginTop: 8}}>{formatElapsed(now - since)}</Text>;
});

function Caller({ui, status}: {ui: CallUi; status: string | number}) {
  const priv = isBlankNumber(ui.number);
  const title = ui.isConference ? 'Conference call' : ui.name ?? (priv ? 'Private number' : formatNumber(ui.number));
  return (
    <View style={{alignItems: 'center', paddingTop: 48, paddingHorizontal: 24}}>
      <View style={{width: 96, height: 96, borderRadius: 48, backgroundColor: BLACK.btn, alignItems: 'center', justifyContent: 'center'}}>
        {ui.isConference || !ui.name ? <Icon name={ui.isConference ? 'people' : 'user'} size={44} color={W} /> : <Text style={{color: W, fontSize: 40}}>{ui.name.charAt(0).toUpperCase()}</Text>}
      </View>
      <Text style={{color: W, fontSize: 30, marginTop: 18, textAlign: 'center'}} numberOfLines={2}>{title}</Text>
      {ui.name && !priv ? <Text style={{color: BLACK.dim, fontSize: 16, marginTop: 4}}>{formatNumber(ui.number)}</Text> : null}
      {typeof status === 'number' ? <Elapsed since={status} /> : <Text style={{color: BLACK.dim, fontSize: 16, marginTop: 8}}>{status}</Text>}
      {ui.simLabel ? <Text style={{color: BLACK.dim, fontSize: 13, marginTop: 4}}>{ui.simLabel}</Text> : null}
      {ui.heldLabel ? <Text style={{color: '#F5C542', fontSize: 14, marginTop: 6}}>{`On hold: ${ui.heldLabel}`}</Text> : null}
    </View>
  );
}

function Round({icon, label, onPress, bg = BLACK.btn, size, active, disabled}: {icon: IconName | string; label?: string; onPress: () => void; bg?: string; size: number; active?: boolean; disabled?: boolean}) {
  const isIcon = icon.length > 1;
  const fg = active ? '#000' : W;
  return (
    <View style={{alignItems: 'center', margin: 9, width: size + 24, opacity: disabled ? 0.35 : 1}}>
      <Tap
        accessibilityRole="button"
        accessibilityLabel={label ?? icon}
        disabled={disabled}
        onPress={onPress}
        scaleTo={0.9}
        style={{width: size, height: size, borderRadius: size / 2, backgroundColor: active ? W : bg, alignItems: 'center', justifyContent: 'center'}}>
        {isIcon ? <Icon name={icon as IconName} size={size * 0.42} color={fg} /> : <Text style={{fontSize: size * 0.42, color: fg}}>{icon}</Text>}
      </Tap>
      {label ? <Text style={{color: W, fontSize: 12.5, marginTop: 6, textAlign: 'center'}}>{label}</Text> : null}
    </View>
  );
}

function useSize() {
  const big = getPref('big_buttons');
  return big ? 84 : 68;
}

function Ringing({ui}: {ui: CallUi}) {
  const size = useSize() + 8;
  const [reply, setReply] = useState(false);
  const [custom, setCustom] = useState('');
  const send = async (text: string) => {
    setReply(false);
    if (!(await Native.hasPermission(P.SEND_SMS)) && !(await ask(P.SEND_SMS))) {
      toast('SMS permission denied — the call was declined without a message.');
      Native.hangUp();
      return;
    }
    Native.rejectWithMessage(text);
  };
  return (
    <View style={{flex: 1, justifyContent: 'space-between'}}>
      <Caller ui={ui} status="Incoming call" />
      <View style={{paddingBottom: 48}}>
        {!isBlankNumber(ui.number) ? (
          <Pressable onPress={() => setReply(true)} style={{alignSelf: 'center', marginBottom: 24, padding: 10}}>
            <View style={{flexDirection: 'row', alignItems: 'center'}}><Icon name="message" size={18} color={W} /><Text style={{color: W, fontSize: 15, marginLeft: 8}}>Reply with message</Text></View>
          </Pressable>
        ) : null}
        <View style={{flexDirection: 'row', justifyContent: 'space-evenly'}}>
          <Round icon="phoneEnd" label="Decline" bg="#E5453A" size={size} onPress={() => Native.hangUp()} />
          <Round icon="phone" label="Answer" bg="#1B8A4B" size={size} onPress={() => Native.answer()} />
        </View>
      </View>
      <Modal visible={reply} transparent animationType="slide" onRequestClose={() => setReply(false)}>
        <Pressable style={{flex: 1, backgroundColor: '#0009'}} onPress={() => setReply(false)} />
        <View style={{backgroundColor: '#1C1C1E', padding: 16, borderTopLeftRadius: 20, borderTopRightRadius: 20}}>
          {QUICK_REPLIES.map(q => (
            <Pressable key={q} onPress={() => send(q)} style={{paddingVertical: 14}}>
              <Text style={{color: W, fontSize: 16}}>{q}</Text>
            </Pressable>
          ))}
          <View style={{flexDirection: 'row', alignItems: 'center'}}>
            <TextInput value={custom} onChangeText={setCustom} placeholder="Write your own…" placeholderTextColor={BLACK.dim} style={{flex: 1, color: W, fontSize: 16, borderBottomWidth: 1, borderColor: BLACK.btn}} />
            <Pressable disabled={!custom.trim()} onPress={() => send(custom.trim())} style={{padding: 12, opacity: custom.trim() ? 1 : 0.4}}>
              <Text style={{color: '#5AC8FA', fontSize: 16}}>Send</Text>
            </Pressable>
          </View>
        </View>
      </Modal>
    </View>
  );
}

function routeName(r: number) {
  return r === ROUTE.SPEAKER ? 'Speaker' : r === ROUTE.BLUETOOTH ? 'Bluetooth' : r === ROUTE.WIRED ? 'Headset' : 'Phone';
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

  const active = ui.state === CALL_STATE.ACTIVE;
  const status =
    ui.state === CALL_STATE.DIALING || ui.state === CALL_STATE.CONNECTING
      ? 'Calling…'
      : ui.state === CALL_STATE.HOLDING
        ? 'On hold'
        : ui.state === CALL_STATE.DISCONNECTING || ui.state === CALL_STATE.DISCONNECTED
          ? 'Ending…'
          : ui.connectTimeMs > 0
            ? ui.connectTimeMs
            : 'Connected';
  const hasExtraRoutes = (audioMask & (ROUTE.BLUETOOTH | ROUTE.WIRED)) !== 0;

  const speaker = () => {
    if (hasExtraRoutes) setRoutes(true);
    else Native.setRoute(audioRoute === ROUTE.SPEAKER ? ROUTE.EARPIECE : ROUTE.SPEAKER);
  };
  const startRec = async () => {
    if (!(await Native.hasPermission(P.RECORD_AUDIO)) && !(await ask(P.RECORD_AUDIO))) {
      toast('Microphone permission is needed to record.');
      return;
    }
    const ok = await Native.startRecording(ui.name ?? ui.number).catch(() => false);
    if (!ok) toast("This phone doesn't allow call recording.");
  };
  const record = () => {
    if (recording) return Native.stopRecording();
    if (getPref('ask_record') || !getPref('consent')) setConsent(true);
    else startRec();
  };

  const controls = (
    <View style={{flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center', maxWidth: (size + 44) * 3}}>
      <Round icon={muted ? 'micOff' : 'mic'} label={muted ? 'Unmute' : 'Mute'} size={size} active={muted} onPress={() => Native.setMuted(!muted)} />
      <Round icon="keypad" label="Keypad" size={size} active={pad} onPress={() => setPad(p => !p)} />
      <Round icon={audioRoute === ROUTE.BLUETOOTH ? 'bluetooth' : audioRoute === ROUTE.WIRED ? 'headset' : 'speaker'} label={routeName(audioRoute)} size={size} active={audioRoute === ROUTE.SPEAKER} onPress={speaker} />
      <Round icon="plus" label="Add call" size={size} disabled={!active} onPress={() => Native.openKeypad()} />
      {ui.canMerge ? (
        <Round icon="merge" label="Merge" size={size} onPress={() => Native.merge()} />
      ) : ui.callCount > 1 ? (
        <Round icon="swap" label="Swap" size={size} onPress={() => Native.swap()} />
      ) : (
        <Round icon="pause" label={ui.state === CALL_STATE.HOLDING ? 'Resume' : 'Hold'} size={size} active={ui.state === CALL_STATE.HOLDING} disabled={!ui.canHold} onPress={() => Native.toggleHold()} />
      )}
      {ui.isConference ? (
        <Round icon="people" label="Participants" size={size} onPress={() => setPeople(true)} />
      ) : (
        <Round icon="record" label={recording ? 'Stop rec' : 'Record'} size={size} active={recording} disabled={!active} onPress={record} />
      )}
    </View>
  );

  const keypad = (
    <View style={{alignItems: 'center'}}>
      <Text style={{color: W, fontSize: 26, minHeight: 34}}>{digits}</Text>
      {[['1', '2', '3'], ['4', '5', '6'], ['7', '8', '9'], ['*', '0', '#']].map(r => (
        <View key={r[0]} style={{flexDirection: 'row'}}>
          {r.map(d => (
            <Round key={d} icon={d} size={size - 6} onPress={() => { setDigits(x => x + d); Native.sendDtmf(d); }} />
          ))}
        </View>
      ))}
    </View>
  );

  return (
    <View style={{flex: 1, flexDirection: landscape ? 'row' : 'column', justifyContent: 'space-between'}}>
      <View style={{flex: landscape ? 1 : undefined}}>
        <Caller ui={ui} status={status} />
        {recording ? <Text style={{color: '#E5453A', textAlign: 'center', marginTop: 8}}>● Recording</Text> : null}
      </View>
      <View style={{alignItems: 'center', paddingBottom: 36, flex: landscape ? 1 : undefined, justifyContent: 'center'}}>
        {pad ? keypad : controls}
        <Round icon="phoneEnd" label="End call" bg="#E5453A" size={size + 6} onPress={() => Native.hangUp()} />
      </View>

      <Modal visible={routes} transparent animationType="fade" onRequestClose={() => setRoutes(false)}>
        <Pressable style={{flex: 1, backgroundColor: '#000A', justifyContent: 'center', padding: 40}} onPress={() => setRoutes(false)}>
          <View style={{backgroundColor: '#1C1C1E', borderRadius: 20, padding: 12}}>
            {[ROUTE.EARPIECE, ROUTE.SPEAKER, ROUTE.BLUETOOTH, ROUTE.WIRED]
              .filter(r => r === ROUTE.SPEAKER || r === ROUTE.EARPIECE || (audioMask & r) !== 0)
              .map(r => (
                <Pressable key={r} onPress={() => { Native.setRoute(r); setRoutes(false); }} style={{padding: 14}}>
                  <Text style={{color: r === audioRoute ? '#5AC8FA' : W, fontSize: 17}}>{routeName(r)}</Text>
                </Pressable>
              ))}
          </View>
        </Pressable>
      </Modal>

      <Modal visible={consent} transparent animationType="fade" onRequestClose={() => setConsent(false)}>
        <View style={{flex: 1, backgroundColor: '#000A', justifyContent: 'center', padding: 28}}>
          <View style={{backgroundColor: '#1C1C1E', borderRadius: 20, padding: 20}}>
            <Text style={{color: W, fontSize: 19, marginBottom: 8}}>Record this call?</Text>
            <Text style={{color: BLACK.dim}}>Recording laws differ by country. Tell the other person you are recording. Some phones record only your side.</Text>
            <View style={{flexDirection: 'row', justifyContent: 'flex-end', marginTop: 16}}>
              <Pressable onPress={() => setConsent(false)} style={{padding: 10}}><Text style={{color: W}}>Cancel</Text></Pressable>
              <Pressable onPress={() => { setConsent(false); setPref('consent', true); startRec(); }} style={{padding: 10}}><Text style={{color: '#5AC8FA'}}>Record</Text></Pressable>
            </View>
          </View>
        </View>
      </Modal>

      <Modal visible={people} transparent animationType="slide" onRequestClose={() => setPeople(false)}>
        <Pressable style={{flex: 1, backgroundColor: '#0009'}} onPress={() => setPeople(false)} />
        <ScrollView style={{backgroundColor: '#1C1C1E', maxHeight: height * 0.6}} contentContainerStyle={{padding: 16}}>
          {ui.participants.map(p => (
            <View key={p.key} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 10}}>
              <Text style={{color: W, flex: 1, fontSize: 16}}>{p.label ?? 'Participant'}</Text>
              {p.canSplit ? <Pressable onPress={() => Native.splitParticipant(p.key)} style={{padding: 8}}><Text style={{color: '#5AC8FA'}}>Private</Text></Pressable> : null}
              {p.canDrop ? <Pressable onPress={() => Native.dropParticipant(p.key)} style={{padding: 8}}><Text style={{color: '#E5453A'}}>Remove</Text></Pressable> : null}
            </View>
          ))}
          <Pressable onPress={() => { setPeople(false); Native.hangUp(); }} style={{paddingVertical: 14}}>
            <Text style={{color: '#E5453A', fontSize: 16}}>End call for everyone</Text>
          </Pressable>
        </ScrollView>
      </Modal>
    </View>
  );
}

function Ended({e}: {e: EndedCall}) {
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const [left, setLeft] = useState(5);
  const has = !isBlankNumber(e.number);
  const close = () => {
    Native.clearEnded();
    Native.closeInCall();
  };
  useEffect(() => {
    timer.current = setInterval(() => setLeft(l => l - 1), 1000);
    return () => {
      if (timer.current) clearInterval(timer.current);
    };
  }, []);
  useEffect(() => {
    if (left <= 0) close();
  }, [left]);
  const stop = () => {
    if (timer.current) clearInterval(timer.current);
  };
  return (
    <Pressable style={{flex: 1, alignItems: 'center', justifyContent: 'center', padding: 24}} onPress={stop}>
      <Text style={{color: BLACK.dim, fontSize: 16}}>Call ended</Text>
      <Text style={{color: W, fontSize: 28, marginTop: 8, textAlign: 'center'}}>{e.name ?? (has ? formatNumber(e.number) : 'Private number')}</Text>
      <Text style={{color: BLACK.dim, fontSize: 16, marginTop: 6}}>{formatDuration(e.durationSec)}</Text>
      <View style={{flexDirection: 'row', marginTop: 36}}>
        {has ? <Round icon="phone" label="Call back" bg="#1B8A4B" size={60} onPress={() => { stop(); Native.clearEnded(); Native.placeCall(e.number, e.simId); }} /> : null}
        {has ? <Round icon="message" label="Message" size={60} onPress={() => { stop(); Native.sendSms(e.number); }} /> : null}
        {has && !e.name ? <Round icon="userPlus" label="Add contact" size={60} onPress={() => { stop(); Native.addToContacts(e.number); }} /> : null}
        <Round icon="close" label="Close" size={60} onPress={close} />
      </View>
    </Pressable>
  );
}

import React, {memo, useEffect, useMemo, useRef, useState} from 'react';
import {Pressable, Text, TextInput, View, useWindowDimensions} from 'react-native';
import {Avatar, Dialog, Muted} from '../components/ui';
import {Icon} from '../components/Icon';
import {Tap} from '../components/Tap';
import {BAR_SPACE} from '../components/GlassBar';
import {useData} from '../data';
import {useDial} from '../dialing';
import {Native} from '../native';
import {getPref} from '../prefs';
import {useTheme} from '../theme';
import {cleanPasted, digitsOnly, formatNumber, matches} from '../logic/dial';

const KEYS: [string, string][] = [
  ['1', ''], ['2', 'ABC'], ['3', 'DEF'], ['4', 'GHI'], ['5', 'JKL'], ['6', 'MNO'],
  ['7', 'PQRS'], ['8', 'TUV'], ['9', 'WXYZ'], ['*', ''], ['0', '+'], ['#', ''],
];

/** One key. Memoised so typing re-renders only the number, not all 12 keys. */
const Key = memo(function Key({d, letters, size, onPress, onLongPress}: {d: string; letters: string; size: number; onPress: (d: string) => void; onLongPress: (d: string) => void}) {
  const t = useTheme();
  return (
    <Tap
      accessibilityLabel={d}
      onPress={() => onPress(d)}
      onLongPress={() => onLongPress(d)}
      delayLongPress={450}
      scaleTo={0.9}
      style={{width: size, height: size, borderRadius: size / 2, marginHorizontal: size * 0.14, alignItems: 'center', justifyContent: 'center', backgroundColor: t.surfaceAlt}}>
      <Text style={{color: t.text, fontSize: size * 0.42, lineHeight: size * 0.5}}>{d}</Text>
      <Text style={{color: t.sub, fontSize: 10, letterSpacing: 1.5, height: 13}}>{letters}</Text>
    </Tap>
  );
});

export function KeypadScreen({request}: {request?: {number: string; seq: number}}) {
  const t = useTheme();
  const {contacts} = useData();
  const {call, voicemail} = useDial();
  const {width, height} = useWindowDimensions();
  const landscape = width > height;
  const [number, setNumber] = useState(request?.number ?? '');
  const [speedAsk, setSpeedAsk] = useState<string | null>(null);
  const numberRef = useRef(number);
  numberRef.current = number;

  // Every dial request (e.g. the same tel: link opened twice) refills the number.
  useEffect(() => {
    if (request) setNumber(request.number);
  }, [request]);

  const suggestions = useMemo(() => {
    if (number.length < 2) return [];
    return contacts.filter(c => matches(number, c.name, c.number)).slice(0, landscape ? 2 : 3);
  }, [number, contacts, landscape]);

  // Stable handlers (they read the latest number through the state setter) so keys don't re-render.
  const press = useMemo(
    () => (d: string) => {
      if (getPref('dial_tones')) Native.playTone(d).catch(() => {});
      if (getPref('dial_vibrate')) Native.haptic().catch(() => {});
      setNumber(n => n + d);
    },
    [],
  );
  const longPress = useMemo(
    () => (d: string) => {
      if (d === '0') return setNumber(n => n + '+');
      if (numberRef.current.length > 0) return setNumber(n => n + d);
      if (d === '1') return voicemail();
      if (/[2-9]/.test(d)) {
        const s = getPref(`speed_${d}`) as string | null;
        if (s) call(s);
        else setSpeedAsk(d);
      }
    },
    [call, voicemail],
  );

  const size = landscape ? Math.min(58, (height - 110) / 5) : Math.min(76, (width - 60) / 3.6, (height - 300) / 6.2);
  const pad = (
    <View style={{alignItems: 'center'}}>
      {[0, 1, 2, 3].map(r => (
        <View key={r} style={{flexDirection: 'row', marginVertical: size * 0.07}}>
          {KEYS.slice(r * 3, r * 3 + 3).map(([d, letters]) => (
            <Key key={d} d={d} letters={letters} size={size} onPress={press} onLongPress={longPress} />
          ))}
        </View>
      ))}
      <View style={{flexDirection: 'row', alignItems: 'center', marginTop: size * 0.18}}>
        <View style={{width: 56}} />
        <Tap
          accessibilityRole="button"
          accessibilityLabel="Call"
          onPress={() => number && call(number)}
          style={{width: size * 2.3, height: size * 0.82, borderRadius: size, backgroundColor: t.green, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', marginHorizontal: 10}}>
          <Icon name="phone" size={24} color="#fff" />
          <Text style={{color: '#fff', fontSize: 17, fontWeight: '600', marginLeft: 8}}>Call</Text>
        </Tap>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Delete"
          onPress={() => setNumber(n => n.slice(0, -1))}
          onLongPress={() => setNumber('')}
          hitSlop={8}
          style={{width: 56, height: 56, alignItems: 'center', justifyContent: 'center', opacity: number ? 1 : 0}}>
          <Icon name="backspace" size={26} color={t.sub} />
        </Pressable>
      </View>
    </View>
  );

  const display = (
    <View style={{flex: 1, justifyContent: 'flex-end', paddingHorizontal: 12, paddingBottom: 6}}>
      <TextInput
        value={number}
        onChangeText={v => setNumber(cleanPasted(v))}
        showSoftInputOnFocus={false}
        accessibilityLabel="Phone number"
        placeholder="Enter a number"
        placeholderTextColor={t.sub}
        style={{color: t.text, fontSize: number.length > 13 ? 28 : 38, textAlign: 'center', paddingVertical: 4, letterSpacing: 0.5}}
      />
      <Text style={{color: t.sub, textAlign: 'center', minHeight: 18, fontSize: 13}}>
        {suggestions.length > 0 ? `${suggestions.length} matching contact${suggestions.length === 1 ? '' : 's'}` : number.length >= 3 ? formatNumber(number) : ''}
      </Text>
      {suggestions.map(c => (
        <Pressable
          key={c.id}
          onPress={() => setNumber(digitsOnly(c.number))}
          style={{flexDirection: 'row', alignItems: 'center', backgroundColor: t.surface, borderRadius: 14, paddingHorizontal: 10, paddingVertical: 7, marginTop: 6}}>
          <Avatar name={c.name} uri={c.photoUri} size={32} />
          <View style={{flex: 1, marginLeft: 10}}>
            <Text style={{color: t.text, fontSize: 15}} numberOfLines={1}>{c.name}</Text>
            <Text style={{color: t.sub, fontSize: 12}}>{formatNumber(c.number)}</Text>
          </View>
          <Tap onPress={() => call(c.number)} accessibilityLabel={`Call ${c.name}`} style={{backgroundColor: t.green, borderRadius: 16, paddingHorizontal: 14, paddingVertical: 7}}>
            <Text style={{color: '#fff', fontWeight: '600'}}>Call</Text>
          </Tap>
        </Pressable>
      ))}
      {number.length >= 3 && suggestions.length === 0 ? (
        <Pressable onPress={() => Native.addToContacts(number)} style={{flexDirection: 'row', alignItems: 'center', alignSelf: 'center', padding: 8}}>
          <Icon name="userPlus" size={20} color={t.primary} />
          <Text style={{color: t.primary, marginLeft: 8, fontSize: 15}}>Add to contacts</Text>
        </Pressable>
      ) : null}
    </View>
  );

  return (
    <View style={{flex: 1, flexDirection: landscape ? 'row' : 'column', paddingBottom: BAR_SPACE - 8}}>
      {display}
      <View style={{justifyContent: 'center', paddingHorizontal: 8}}>{pad}</View>
      <Dialog visible={speedAsk !== null} title="Speed dial" confirm="OK" onConfirm={() => setSpeedAsk(null)} onCancel={() => setSpeedAsk(null)}>
        <Muted>{`No contact is set for key ${speedAsk}. On the Favourites tab, tap ⋮ next to a name to assign one.`}</Muted>
      </Dialog>
    </View>
  );
}

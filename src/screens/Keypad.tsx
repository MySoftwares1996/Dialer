import React, {useEffect, useMemo, useState} from 'react';
import {Pressable, Text, TextInput, View, useWindowDimensions} from 'react-native';
import {Avatar, Chip, Dialog, Muted} from '../components/ui';
import {useData} from '../data';
import {useDial} from '../dialing';
import {Native} from '../native';
import {usePrefs} from '../prefs';
import {useTheme} from '../theme';
import {cleanPasted, digitsOnly, formatNumber, matches} from '../logic/dial';

const KEYS: [string, string][] = [
  ['1', ''], ['2', 'ABC'], ['3', 'DEF'], ['4', 'GHI'], ['5', 'JKL'], ['6', 'MNO'],
  ['7', 'PQRS'], ['8', 'TUV'], ['9', 'WXYZ'], ['*', ''], ['0', '+'], ['#', ''],
];

export function KeypadScreen({request}: {request?: {number: string; seq: number}}) {
  const t = useTheme();
  const {contacts} = useData();
  const {call, voicemail} = useDial();
  const {get} = usePrefs();
  const {width, height} = useWindowDimensions();
  const landscape = width > height;
  const [number, setNumber] = useState(request?.number ?? '');
  const [speedAsk, setSpeedAsk] = useState<string | null>(null);

  // Every dial request (e.g. the same tel: link opened twice) refills the number.
  useEffect(() => {
    if (request) setNumber(request.number);
  }, [request]);

  const suggestions = useMemo(() => {
    if (number.length < 2) return [];
    return contacts.filter(c => matches(number, c.name, c.number)).slice(0, 3);
  }, [number, contacts]);

  const press = (d: string) => {
    if (get('dial_tones')) Native.playTone(d).catch(() => {});
    if (get('dial_vibrate')) Native.haptic().catch(() => {});
    setNumber(n => n + d);
  };
  const longPress = (d: string) => {
    if (d === '0') return setNumber(n => n + '+');
    if (d === '1') return number.length === 0 ? voicemail() : press(d);
    if (/[2-9]/.test(d) && number.length === 0) {
      const s = get(`speed_${d}`) as string | null;
      if (s) return call(s);
      return setSpeedAsk(d);
    }
  };

  const sz = landscape ? Math.min(60, (height - 120) / 4 - 10) : Math.min(78, (width - 64) / 3 - 14);
  const callBtn = (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel="Call"
      onPress={() => number && call(number)}
      style={{width: sz + 20, height: sz, borderRadius: sz / 2, backgroundColor: t.green, alignItems: 'center', justifyContent: 'center'}}>
      <Text style={{color: '#fff', fontSize: 28}}>📞</Text>
    </Pressable>
  );
  const pad = (
    <View style={{alignItems: 'center'}}>
      {[0, 1, 2, 3].map(r => (
        <View key={r} style={{flexDirection: 'row', marginVertical: 5}}>
          {KEYS.slice(r * 3, r * 3 + 3).map(([d, letters]) => (
            <Pressable
              key={d}
              accessibilityLabel={d}
              onPress={() => press(d)}
              onLongPress={() => longPress(d)}
              delayLongPress={400}
              android_ripple={{color: t.surfaceAlt, radius: sz / 2}}
              style={{width: sz, height: sz, borderRadius: sz / 2, marginHorizontal: 8, alignItems: 'center', justifyContent: 'center', backgroundColor: t.surfaceAlt + '66'}}>
              <Text style={{color: t.text, fontSize: sz * 0.4}}>{d}</Text>
              {letters ? <Text style={{color: t.sub, fontSize: 10, letterSpacing: 1}}>{letters}</Text> : null}
            </Pressable>
          ))}
        </View>
      ))}
      <View style={{flexDirection: 'row', alignItems: 'center', marginTop: 6}}>
        <View style={{width: sz}} />
        {callBtn}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Delete"
          onPress={() => setNumber(n => n.slice(0, -1))}
          onLongPress={() => setNumber('')}
          style={{width: sz, height: sz, alignItems: 'center', justifyContent: 'center', opacity: number ? 1 : 0.3}}>
          <Text style={{color: t.text, fontSize: 26}}>⌫</Text>
        </Pressable>
      </View>
    </View>
  );

  const display = (
    <View style={{flex: 1, justifyContent: 'flex-end', paddingHorizontal: 16}}>
      <TextInput
        value={number}
        onChangeText={v => setNumber(cleanPasted(v))}
        showSoftInputOnFocus={false}
        accessibilityLabel="Phone number"
        placeholder="Enter number"
        placeholderTextColor={t.sub}
        style={{color: t.text, fontSize: number.length > 14 ? 24 : 34, textAlign: 'center', paddingVertical: 8}}
      />
      <Text style={{color: t.sub, textAlign: 'center', minHeight: 20}}>{number ? formatNumber(number) : ''}</Text>
      <View style={{minHeight: 56, alignItems: 'center'}}>
        {suggestions.map(c => (
          <Pressable key={c.id} onPress={() => setNumber(digitsOnly(c.number))} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 3}}>
            <Avatar name={c.name} uri={c.photoUri} size={28} />
            <Text style={{color: t.text, marginLeft: 8}}>{`${c.name}  ${formatNumber(c.number)}`}</Text>
          </Pressable>
        ))}
        {number.length >= 3 && suggestions.length === 0 ? (
          <Chip label="Add to contacts" onPress={() => Native.addToContacts(number)} />
        ) : null}
      </View>
    </View>
  );

  return (
    <View style={{flex: 1, flexDirection: landscape ? 'row' : 'column', paddingBottom: landscape ? 8 : 100}}>
      {display}
      <View style={{justifyContent: 'center', paddingHorizontal: 8}}>{pad}</View>
      <Dialog visible={speedAsk !== null} title="Speed dial" confirm="OK" onConfirm={() => setSpeedAsk(null)} onCancel={() => setSpeedAsk(null)}>
        <Muted>{`No contact is set for key ${speedAsk}. Long-press a favourite on the Favourites tab to assign one.`}</Muted>
      </Dialog>
    </View>
  );
}

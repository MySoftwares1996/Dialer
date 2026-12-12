import React, {useMemo, useState} from 'react';
import {Pressable, ScrollView, Text, View, useWindowDimensions} from 'react-native';
import {Avatar, Chip, Empty, IconBtn, Muted, Section, Sheet} from '../components/ui';
import {Icon} from '../components/Icon';
import {Tap} from '../components/Tap';
import {BAR_SPACE, useBar} from '../components/GlassBar';
import {ContactSheet} from './ContactSheet';
import {useData} from '../data';
import {useDial} from '../dialing';
import {Native} from '../native';
import {usePrefs} from '../prefs';
import {P, ask} from '../permissions';
import {toast} from '../toast';
import {useTheme} from '../theme';
import {toPeople} from '../logic/contacts';
import {formatNumber} from '../logic/dial';

const DIGITS = [2, 3, 4, 5, 6, 7, 8, 9];

export function FavouritesScreen({onOpenContacts}: {onOpenContacts: () => void}) {
  const t = useTheme();
  const {contacts, index, reload} = useData();
  const {call} = useDial();
  const {get, set} = usePrefs();
  const {width} = useWindowDimensions();
  const cols = width > 700 ? 5 : 3;
  const cell = Math.floor((width - 16) / cols);
  const [menu, setMenu] = useState<{contactId: number; name: string; number: string} | null>(null);
  const [details, setDetails] = useState<number | null>(null);

  const favs = useMemo(() => toPeople(contacts).filter(p => p.starred), [contacts]);
  const speed = DIGITS.map(d => ({digit: d, number: get(`speed_${d}`) as string | null})).filter(s => !!s.number);
  const unstar = async (id: number) => {
    const ok = ((await Native.hasPermission(P.WRITE_CONTACTS)) || (await ask(P.WRITE_CONTACTS))) && (await Native.setStarred(id, false));
    if (ok) reload();
    else toast('Allow contacts access to change favourites.');
  };
  const {onScroll} = useBar();
  const keyOf = (n: string) => DIGITS.find(d => get(`speed_${d}`) === n);

  const menuItem = (label: string, icon: Parameters<typeof Icon>[0]['name'], onPress: () => void, color?: string) => (
    <Pressable onPress={onPress} android_ripple={{color: t.surfaceAlt}} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 13}}>
      <Icon name={icon} size={22} color={color ?? t.sub} />
      <Text style={{color: color ?? t.text, fontSize: 16, marginLeft: 16}}>{label}</Text>
    </Pressable>
  );

  return (
    <ScrollView onScroll={onScroll} scrollEventThrottle={32} contentContainerStyle={{paddingHorizontal: 8, paddingBottom: BAR_SPACE}}>
      {favs.length === 0 ? <Empty text="No favourites yet. Tap + to pick contacts, then tap ☆ on their page." /> : null}
      <View style={{flexDirection: 'row', flexWrap: 'wrap'}}>
        {favs.map(p => {
          const k = keyOf(p.numbers[0]);
          return (
            <View key={p.contactId} style={{width: cell, alignItems: 'center', paddingVertical: 10}}>
              <Tap onPress={() => call(p.numbers[0])} onLongPress={() => setMenu({contactId: p.contactId, name: p.name, number: p.numbers[0]})} accessibilityLabel={`Call ${p.name}`} style={{alignItems: 'center'}}>
                <Avatar name={p.name} uri={p.photoUri} size={Math.min(76, cell - 30)} />
              </Tap>
              <View style={{flexDirection: 'row', alignItems: 'center', marginTop: 4, maxWidth: cell - 4}}>
                <Text numberOfLines={1} style={{color: t.text, flexShrink: 1, marginLeft: 12}}>{p.name}</Text>
                <Pressable hitSlop={10} accessibilityLabel={`Options for ${p.name}`} onPress={() => setMenu({contactId: p.contactId, name: p.name, number: p.numbers[0]})} style={{paddingHorizontal: 2}}>
                  <Icon name="more" size={18} color={t.sub} />
                </Pressable>
              </View>
              {k ? <Text style={{color: t.sub, fontSize: 11}}>{`Speed dial ${k}`}</Text> : null}
            </View>
          );
        })}
        <View style={{width: cell, alignItems: 'center', paddingVertical: 10}}>
          <Tap onPress={onOpenContacts} accessibilityLabel="Add favourite" style={{width: Math.min(76, cell - 30), height: Math.min(76, cell - 30), borderRadius: 40, backgroundColor: t.surfaceAlt, alignItems: 'center', justifyContent: 'center'}}>
            <Icon name="plus" size={30} color={t.primary} />
          </Tap>
          <Text style={{color: t.text, marginTop: 4}}>Add</Text>
        </View>
      </View>

      {speed.length > 0 ? <Section title="SPEED DIAL" /> : null}
      {speed.map(s => {
        const c = index.find(s.number!);
        return (
          <Pressable key={s.digit} onPress={() => call(s.number!)} android_ripple={{color: t.surfaceAlt}} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 6, paddingHorizontal: 8}}>
            <View style={{width: 40, height: 40, borderRadius: 20, backgroundColor: t.surfaceAlt, alignItems: 'center', justifyContent: 'center', marginRight: 14}}>
              <Text style={{color: t.text, fontWeight: '700', fontSize: 16}}>{s.digit}</Text>
            </View>
            <View style={{flex: 1}}>
              <Text style={{color: t.text, fontSize: 16}}>{c?.name ?? formatNumber(s.number!)}</Text>
              <Muted>{c ? formatNumber(s.number!) : `Long-press ${s.digit} on the keypad`}</Muted>
            </View>
            <IconBtn icon="close" label={`Remove speed dial ${s.digit}`} color={t.sub} onPress={() => set(`speed_${s.digit}`, null)} />
          </Pressable>
        );
      })}

      <Sheet visible={menu !== null} onClose={() => setMenu(null)}>
        <Text style={{color: t.text, fontSize: 20}}>{menu?.name}</Text>
        <Muted style={{marginBottom: 6}}>{menu ? formatNumber(menu.number) : ''}</Muted>
        {menu ? (
          <>
            {menuItem('Call', 'phone', () => { call(menu.number); setMenu(null); }, t.green)}
            {menuItem('Message', 'message', () => { Native.sendSms(menu.number); setMenu(null); })}
            {menuItem('Contact details', 'user', () => { setDetails(menu.contactId); setMenu(null); })}
            {menuItem('Remove from favourites', 'star', () => { unstar(menu.contactId); setMenu(null); })}
          </>
        ) : null}
        <Section title="SPEED-DIAL KEY (LONG-PRESS ON KEYPAD)" />
        <View style={{flexDirection: 'row', flexWrap: 'wrap', paddingHorizontal: 8}}>
          {DIGITS.map(d => {
            const on = !!menu && get(`speed_${d}`) === menu.number;
            return <Chip key={d} label={String(d)} selected={on} onPress={() => menu && set(`speed_${d}`, on ? null : menu.number)} />;
          })}
        </View>
      </Sheet>
      <ContactSheet contactId={details} onClose={() => setDetails(null)} />
    </ScrollView>
  );
}

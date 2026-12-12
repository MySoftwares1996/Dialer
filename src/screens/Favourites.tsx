import React, {useMemo, useState} from 'react';
import {Pressable, ScrollView, Text, View, useWindowDimensions} from 'react-native';
import {Avatar, Btn, Chip, Empty, Muted, Sheet} from '../components/ui';
import {ContactSheet} from './ContactSheet';
import {useData} from '../data';
import {useDial} from '../dialing';
import {usePrefs} from '../prefs';
import {useTheme} from '../theme';
import {toPeople} from '../logic/contacts';
import {formatNumber} from '../logic/dial';

export function FavouritesScreen({onOpenContacts}: {onOpenContacts: () => void}) {
  const t = useTheme();
  const {contacts, index} = useData();
  const {call} = useDial();
  const {get, set} = usePrefs();
  const {width} = useWindowDimensions();
  const cols = width > 700 ? 5 : 3;
  const cell = (width - 16 * 2) / cols;
  const [menu, setMenu] = useState<{contactId: number; name: string; number: string} | null>(null);
  const [details, setDetails] = useState<number | null>(null);

  const favs = useMemo(() => toPeople(contacts).filter(p => p.starred), [contacts]);
  const speed = [2, 3, 4, 5, 6, 7, 8, 9]
    .map(d => ({digit: d, number: get(`speed_${d}`) as string | null}))
    .filter(s => !!s.number);

  const assign = (digit: number) => {
    if (!menu) return;
    set(`speed_${digit}`, menu.number);
    setMenu(null);
  };

  const tile = (key: string, name: string, photo: string | null, sub: string | null, onPress: () => void, onLong?: () => void) => (
    <Pressable key={key} onPress={onPress} onLongPress={onLong} accessibilityLabel={name} style={{width: cell, alignItems: 'center', paddingVertical: 10}}>
      <Avatar name={name} uri={photo} size={Math.min(76, cell - 28)} />
      <Text numberOfLines={1} style={{color: t.text, marginTop: 6, maxWidth: cell - 8}}>{name}</Text>
      {sub ? <Text style={{color: t.sub, fontSize: 11}}>{sub}</Text> : null}
    </Pressable>
  );

  return (
    <ScrollView contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 110}}>
      {favs.length === 0 && speed.length === 0 ? (
        <Empty text={'No favourites yet. Star a contact or long-press a name to set a speed-dial key.'} />
      ) : null}
      <View style={{flexDirection: 'row', flexWrap: 'wrap'}}>
        {favs.map(p =>
          tile(`f${p.contactId}`, p.name, p.photoUri, null, () => call(p.numbers[0]), () =>
            setMenu({contactId: p.contactId, name: p.name, number: p.numbers[0]}),
          ),
        )}
        {tile('add', '+  Add', null, null, onOpenContacts)}
      </View>
      {speed.length > 0 ? (
        <View>
          <Text style={{color: t.primary, fontSize: 12, fontWeight: '700', marginTop: 12}}>SPEED DIAL</Text>
          {speed.map(s => {
            const c = index.find(s.number!);
            return (
              <Pressable key={s.digit} onPress={() => call(s.number!)} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 8}}>
                <View style={{width: 36, height: 36, borderRadius: 18, backgroundColor: t.surfaceAlt, alignItems: 'center', justifyContent: 'center', marginRight: 14}}>
                  <Text style={{color: t.text, fontWeight: '700'}}>{s.digit}</Text>
                </View>
                <View style={{flex: 1}}>
                  <Text style={{color: t.text, fontSize: 16}}>{c?.name ?? formatNumber(s.number!)}</Text>
                  {c ? <Muted>{formatNumber(s.number!)}</Muted> : null}
                </View>
                <Btn kind="text" label="Remove" onPress={() => set(`speed_${s.digit}`, null)} />
              </Pressable>
            );
          })}
        </View>
      ) : null}

      <Sheet visible={menu !== null} onClose={() => setMenu(null)}>
        <Text style={{color: t.text, fontSize: 20}}>{menu?.name}</Text>
        <Muted style={{marginBottom: 8}}>{menu ? formatNumber(menu.number) : ''}</Muted>
        <View style={{flexDirection: 'row'}}>
          <Btn kind="tonal" label="Details" onPress={() => { setDetails(menu!.contactId); setMenu(null); }} />
        </View>
        <Text style={{color: t.primary, fontSize: 12, fontWeight: '700', marginTop: 16}}>ASSIGN SPEED DIAL KEY</Text>
        <View style={{flexDirection: 'row', flexWrap: 'wrap'}}>
          {[2, 3, 4, 5, 6, 7, 8, 9].map(d => (
            <Chip key={d} label={String(d)} selected={get(`speed_${d}`) === menu?.number} onPress={() => assign(d)} />
          ))}
        </View>
      </Sheet>
      <ContactSheet contactId={details} onClose={() => setDetails(null)} />
    </ScrollView>
  );
}

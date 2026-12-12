import React, {useMemo, useState} from 'react';
import {FlatList, Text, TextInput, View} from 'react-native';
import {ActionIcon, Avatar, Empty, Row} from '../components/ui';
import {PermissionCard} from './PermissionCard';
import {ContactSheet} from './ContactSheet';
import {useData} from '../data';
import {useDial} from '../dialing';
import {P, usePermission} from '../permissions';
import {useTheme} from '../theme';
import {toPeople} from '../logic/contacts';
import {digitsOnly, formatNumber} from '../logic/dial';

export function ContactsScreen() {
  const t = useTheme();
  const {contacts} = useData();
  const {call} = useDial();
  const perm = usePermission(P.READ_CONTACTS);
  const [query, setQuery] = useState('');
  const [openId, setOpenId] = useState<number | null>(null);
  const people = useMemo(() => toPeople(contacts), [contacts]);
  const filtered = useMemo(() => {
    const q = query.trim();
    if (!q) return people;
    const digits = digitsOnly(q).replace(/\D/g, '');
    return people.filter(
      p => p.name.toLowerCase().includes(q.toLowerCase()) || (digits.length > 0 && p.numbers.some(n => digitsOnly(n).includes(digits))),
    );
  }, [people, query]);

  return (
    <View style={{flex: 1}}>
      <TextInput
        value={query}
        onChangeText={setQuery}
        placeholder="Search contacts"
        placeholderTextColor={t.sub}
        accessibilityLabel="Search contacts"
        style={{margin: 12, paddingHorizontal: 18, paddingVertical: 8, borderRadius: 28, backgroundColor: t.surfaceAlt, color: t.text, fontSize: 15}}
      />
      {!perm.granted ? (
        <PermissionCard
          title="Allow contacts access"
          body="Dialer needs permission to show names and photos for your contacts. It never leaves your phone."
          blocked={perm.blocked}
          onPress={perm.request}
        />
      ) : filtered.length === 0 ? (
        <Empty text="No contacts found" />
      ) : (
        <FlatList
          data={filtered}
          keyExtractor={p => String(p.contactId)}
          contentContainerStyle={{paddingBottom: 110}}
          renderItem={({item: p}) => (
            <Row
              onPress={() => setOpenId(p.contactId)}
              left={<Avatar name={p.name} uri={p.photoUri} size={44} />}
              title={p.name}
              subtitle={<Text style={{color: t.sub, fontSize: 13, marginTop: 2}}>{formatNumber(p.numbers[0]) + (p.numbers.length > 1 ? `  +${p.numbers.length - 1} more` : '')}</Text>}
              right={<ActionIcon icon="📞" label="Call" onPress={() => call(p.numbers[0])} />}
            />
          )}
        />
      )}
      <ContactSheet contactId={openId} onClose={() => setOpenId(null)} />
    </View>
  );
}

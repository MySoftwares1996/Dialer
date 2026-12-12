import React, {memo, useCallback, useDeferredValue, useEffect, useMemo, useRef, useState} from 'react';
import {FlatList, Text, TextInput, View} from 'react-native';
import {Avatar, Empty, IconBtn, Row, SearchBar} from '../components/ui';
import {PermissionCard} from './PermissionCard';
import {ContactSheet} from './ContactSheet';
import {useData} from '../data';
import {useDial} from '../dialing';
import {P, usePermission} from '../permissions';
import {useTheme} from '../theme';
import {ContactPerson, toPeople} from '../logic/contacts';
import {digitsOnly, formatNumber} from '../logic/dial';
import {LIST_PERF} from '../components/listPerf';
import {BAR_SPACE, useBar} from '../components/GlassBar';

const PersonRow = memo(function PersonRow({p, onOpen, onCall}: {p: ContactPerson; onOpen: (id: number) => void; onCall: (n: string) => void}) {
  const t = useTheme();
  return (
    <Row
      onPress={() => onOpen(p.contactId)}
      left={<Avatar name={p.name} uri={p.photoUri} size={44} />}
      title={p.name}
      subtitle={<Text style={{color: t.sub, fontSize: 13, marginTop: 2}}>{formatNumber(p.numbers[0]) + (p.numbers.length > 1 ? `  +${p.numbers.length - 1} more` : '')}</Text>}
      right={<IconBtn icon="phone" label={`Call ${p.name}`} color={t.green} onPress={() => onCall(p.numbers[0])} />}
    />
  );
});

export function ContactsScreen() {
  const {contacts} = useData();
  const {call} = useDial();
  const perm = usePermission(P.READ_CONTACTS);
  const [query, setQuery] = useState('');
  const deferred = useDeferredValue(query); // typing stays instant; filtering catches up
  const [openId, setOpenId] = useState<number | null>(null);
  const people = useMemo(() => toPeople(contacts), [contacts]);
  const filtered = useMemo(() => {
    const q = deferred.trim();
    if (!q) return people;
    const digits = digitsOnly(q).replace(/\D/g, '');
    return people.filter(
      p => p.name.toLowerCase().includes(q.toLowerCase()) || (digits.length > 0 && p.numbers.some(n => digitsOnly(n).includes(digits))),
    );
  }, [people, deferred]);
  const onOpen = useCallback((id: number) => setOpenId(id), []);

  // The shrunken tab bar's search button: jump to the top and open the keyboard on the search field.
  const {onScroll, searchSeq} = useBar();
  const listRef = useRef<FlatList<ContactPerson>>(null);
  const searchRef = useRef<TextInput>(null);
  useEffect(() => {
    if (!searchSeq) return;
    listRef.current?.scrollToOffset({offset: 0, animated: true});
    searchRef.current?.focus();
  }, [searchSeq]);

  return (
    <View style={{flex: 1}}>
      <SearchBar value={query} onChange={setQuery} placeholder="Search contacts" inputRef={searchRef} />
      {!perm.granted ? (
        <PermissionCard
          title="Allow contacts access"
          body="Dialer needs permission to show names and photos for your contacts. It never leaves your phone."
          blocked={perm.blocked}
          onPress={perm.request}
        />
      ) : filtered.length === 0 ? (
        <Empty text={query ? 'No contacts match' : 'No contacts yet'} />
      ) : (
        <FlatList
          {...LIST_PERF}
          ref={listRef}
          data={filtered}
          keyExtractor={p => String(p.contactId)}
          keyboardShouldPersistTaps="handled"
          onScroll={onScroll}
          scrollEventThrottle={32}
          contentContainerStyle={{paddingBottom: BAR_SPACE}}
          renderItem={({item}) => <PersonRow p={item} onOpen={onOpen} onCall={call} />}
        />
      )}
      <ContactSheet contactId={openId} onClose={() => setOpenId(null)} />
    </View>
  );
}

import React, {useEffect, useMemo, useState} from 'react';
import {ActivityIndicator, Text, View} from 'react-native';
import {ActionIcon, Avatar, Btn, IconBtn, Muted, Row, Section, Sheet} from '../components/ui';
import {CallTypeIcon} from '../components/CallTypeIcon';
import {useData} from '../data';
import {useDial} from '../dialing';
import {Native} from '../native';
import {P, ask} from '../permissions';
import {useNeedsDefault} from '../needsDefault';
import {toast} from '../toast';
import {useTheme} from '../theme';
import type {ContactDetails} from '../logic/contacts';
import {formatNumber, sameNumber} from '../logic/dial';
import {formatDateTime, formatDuration, relativeTime} from '../logic/format';
import {typeLabel} from '../logic/recents';

export function ContactSheet({contactId, onClose}: {contactId: number | null; onClose: () => void}) {
  const t = useTheme();
  const {recents, reload} = useData();
  const {call} = useDial();
  const needs = useNeedsDefault();
  const [d, setD] = useState<ContactDetails | null>(null);
  const [starred, setStarred] = useState(false);

  useEffect(() => {
    setD(null);
    if (contactId == null) return;
    let alive = true;
    Native.contactDetails(contactId).then(v => {
      if (alive) {
        setD(v);
        setStarred(v?.starred ?? false);
      }
    });
    return () => {
      alive = false;
    };
  }, [contactId]);

  const history = useMemo(
    () => (d ? recents.filter(r => d.phones.some(p => sameNumber(p.value, r.number))).slice(0, 15) : []),
    [recents, d],
  );
  if (contactId == null) return null;

  const toggleStar = async () => {
    if (!d) return;
    const want = !starred;
    const granted = (await Native.hasPermission('android.permission.WRITE_CONTACTS')) || (await ask(P.WRITE_CONTACTS));
    if (granted && (await Native.setStarred(d.contactId, want))) {
      setStarred(want);
      reload();
    } else toast('Allow contacts access to change favourites.');
  };

  const first = d?.phones[0]?.value;
  return (
    <Sheet visible onClose={onClose}>
      {!d ? (
        <View style={{padding: 48, alignItems: 'center'}}>
          <ActivityIndicator color={t.primary} />
        </View>
      ) : (
        <View>
          <View style={{alignItems: 'center'}}>
            <Avatar name={d.name} uri={d.photoUri} size={88} />
            <View style={{flexDirection: 'row', alignItems: 'center', marginTop: 12}}>
              <Text style={{color: t.text, fontSize: 26}}>{d.name}</Text>
              <IconBtn icon={starred ? 'starFilled' : 'star'} label={starred ? 'Remove from favourites' : 'Add to favourites'} color={starred ? t.star : t.sub} onPress={toggleStar} />
            </View>
            {d.company ? <Muted>{d.company}</Muted> : null}
            {history[0] ? <Muted>{`Last call: ${typeLabel(history[0].type)} · ${relativeTime(history[0].date)}`}</Muted> : null}
          </View>

          <View style={{flexDirection: 'row', justifyContent: 'space-evenly', marginVertical: 14}}>
            <ActionIcon icon="phone" label="Call" disabled={!first} onPress={() => first && call(first)} />
            <ActionIcon icon="message" label="Message" disabled={!first} onPress={() => first && Native.sendSms(first)} />
            <ActionIcon icon="edit" label="Edit" onPress={() => Native.editContact(d.contactId)} />
            <ActionIcon
              icon="share"
              label="Share"
              onPress={() => Native.shareText([d.name, ...d.phones.map(p => p.value), ...d.emails.map(e => e.value)].join('\n'))}
            />
            <ActionIcon
              icon="block"
              label="Block"
              disabled={!first}
              onPress={() =>
                needs.run(async () => {
                  toast((await Native.block(first!)) ? 'Number blocked' : "Couldn't block that number.");
                })
              }
            />
          </View>

          <Section title="PHONE NUMBERS" />
          {d.phones.length === 0 ? <Muted style={{padding: 16}}>No phone numbers</Muted> : null}
          {d.phones.map(ph => (
            <Row
              key={ph.value}
              title={formatNumber(ph.value)}
              subtitle={ph.label}
              onPress={() => call(ph.value)}
              right={
                <View style={{flexDirection: 'row'}}>
                  <IconBtn icon="message" label="Message" color={t.primary} onPress={() => Native.sendSms(ph.value)} />
                  <IconBtn icon="phone" label="Call" color={t.green} onPress={() => call(ph.value)} />
                </View>
              }
            />
          ))}
          {d.emails.length > 0 ? <Section title="EMAIL" /> : null}
          {d.emails.map(e => (
            <Row key={e.value} title={e.value} subtitle={e.label} onPress={() => Native.openUrl(`mailto:${e.value}`)} />
          ))}
          <Section title="RECENT CALLS" />
          {history.length === 0 ? <Muted style={{padding: 16}}>No calls with this contact</Muted> : null}
          {history.map(h => (
            <Row
              key={h.id}
              left={<CallTypeIcon type={h.type} />}
              title={formatDateTime(h.date)}
              right={<Text style={{color: t.sub}}>{h.durationSec > 0 ? formatDuration(h.durationSec) : '—'}</Text>}
            />
          ))}
          <View style={{alignItems: 'center', marginTop: 8}}>
            <Btn kind="text" label="Open in Contacts app" onPress={() => Native.openContact(d.contactId)} />
          </View>
        </View>
      )}
      {needs.dialog}
    </Sheet>
  );
}

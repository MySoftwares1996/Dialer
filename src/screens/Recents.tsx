import React, {useMemo, useState} from 'react';
import {FlatList, Text, TextInput, View} from 'react-native';
import {Avatar, ActionIcon, Btn, Dialog, Empty, PillTabs, Row, Section, Sheet} from '../components/ui';
import {SwipeRow} from '../components/SwipeRow';
import {PermissionCard} from './PermissionCard';
import {useData} from '../data';
import {useDial} from '../dialing';
import {Native} from '../native';
import {P, ask, usePermission} from '../permissions';
import {useNeedsDefault} from '../needsDefault';
import {toast} from '../toast';
import {useTheme} from '../theme';
import {ContactIndex} from '../logic/contacts';
import {formatNumber, digitsOnly, isBlankNumber} from '../logic/dial';
import {formatDateTime, formatDuration, relativeTime} from '../logic/format';
import {CALL_INCOMING, CALL_OUTGOING, CallEntry, CallGroup, groupCalls, isMissed, sameCaller, toRows, typeLabel} from '../logic/recents';

interface Who {
  title: string;
  name: string | null;
  photo: string | null;
}

function resolve(c: CallEntry, index: ContactIndex): Who {
  const contact = isBlankNumber(c.number) ? null : index.find(c.number);
  const name = c.name ?? contact?.name ?? null;
  const title = name ?? (isBlankNumber(c.number) ? 'Private number' : formatNumber(c.number));
  return {title, name, photo: contact?.photoUri ?? null};
}

const typeIcon = (type: number) => (type === CALL_OUTGOING ? '↗' : type === CALL_INCOMING ? '↙' : '↘');

const HEADERS = {today: 'TODAY', yesterday: 'YESTERDAY', earlier: 'EARLIER'};

export function RecentsScreen() {
  const t = useTheme();
  const {recents, index, reload} = useData();
  const {call} = useDial();
  const perm = usePermission(P.READ_CALL_LOG);
  const [missedOnly, setMissedOnly] = useState(false);
  const [query, setQuery] = useState('');
  const [selected, setSelected] = useState<CallEntry | null>(null);

  const groups = useMemo(() => {
    const base = groupCalls(missedOnly ? recents.filter(r => isMissed(r.type)) : recents);
    const q = query.trim();
    if (!q) return base;
    const digits = digitsOnly(q).replace(/\D/g, '');
    return base.filter(g => {
      const who = resolve(g.latest, index);
      return (
        who.name?.toLowerCase().includes(q.toLowerCase()) === true ||
        (digits.length > 0 && digitsOnly(g.latest.number).includes(digits))
      );
    });
  }, [recents, missedOnly, query, index]);
  const rows = useMemo(() => toRows(groups, Date.now()), [groups]);

  return (
    <View style={{flex: 1}}>
      <TextInput
        value={query}
        onChangeText={setQuery}
        placeholder="Search name or number"
        placeholderTextColor={t.sub}
        accessibilityLabel="Search calls"
        style={{
          marginHorizontal: 16, marginVertical: 4, paddingHorizontal: 18, paddingVertical: 8, borderRadius: 28,
          backgroundColor: t.surfaceAlt, color: t.text, fontSize: 15,
        }}
      />
      <PillTabs options={['All', 'Missed']} selected={missedOnly ? 1 : 0} onSelect={i => setMissedOnly(i === 1)} />
      {!perm.granted ? (
        <PermissionCard
          title="Allow call-log access"
          body="Dialer needs permission to show your recent calls. It never leaves your phone."
          blocked={perm.blocked}
          onPress={perm.request}
        />
      ) : groups.length === 0 ? (
        <Empty text={query ? 'No matches' : missedOnly ? 'No missed calls' : 'No recent calls'} />
      ) : (
        <FlatList
          data={rows}
          contentContainerStyle={{paddingBottom: 110}}
          keyExtractor={r => (r.kind === 'header' ? `h-${r.bucket}` : `g-${r.group.latest.id}`)}
          renderItem={({item}) =>
            item.kind === 'header' ? (
              <Section title={HEADERS[item.bucket]} />
            ) : (
              <CallRow g={item.group} who={resolve(item.group.latest, index)} onOpen={() => setSelected(item.group.latest)} onCall={call} />
            )
          }
        />
      )}
      <HistorySheet rep={selected} onClose={() => setSelected(null)} onChanged={reload} />
    </View>
  );
}

function CallRow({g, who, onOpen, onCall}: {g: CallGroup; who: Who; onOpen: () => void; onCall: (n: string) => void}) {
  const t = useTheme();
  const c = g.latest;
  const missed = isMissed(c.type);
  const has = !isBlankNumber(c.number);
  return (
    <SwipeRow enabled={has} onSwipeRight={() => onCall(c.number)} onSwipeLeft={() => Native.sendSms(c.number)}>
      <Row
        onPress={onOpen}
        left={<Avatar name={who.name ?? '?'} uri={who.photo} size={44} />}
        title={who.title + (g.count > 1 ? ` (${g.count})` : '')}
        titleColor={missed ? t.missed : undefined}
        subtitle={
          <Text style={{color: t.sub, fontSize: 13, marginTop: 2}} numberOfLines={1}>
            <Text style={{color: missed ? t.missed : t.sub}}>{typeIcon(c.type)}</Text>
            {`  ${relativeTime(c.date)}`}
          </Text>
        }
        right={has ? <ActionIcon icon="📞" label="Call" onPress={() => onCall(c.number)} /> : undefined}
      />
    </SwipeRow>
  );
}

function HistorySheet({rep, onClose, onChanged}: {rep: CallEntry | null; onClose: () => void; onChanged: () => void}) {
  const t = useTheme();
  const {recents, index} = useData();
  const {call} = useDial();
  const needs = useNeedsDefault();
  const [confirmDelete, setConfirmDelete] = useState(false);
  const history = useMemo(() => (rep ? recents.filter(r => sameCaller(r, rep)) : []), [recents, rep]);
  if (!rep) return null;
  const who = resolve(rep, index);
  const has = !isBlankNumber(rep.number);

  const doDelete = async () => {
    const ids = history.map(h => h.id);
    const ok = await Native.deleteCallLog(ids);
    toast(ok ? 'Deleted from history' : 'Allow call-log access in app settings to delete calls.');
    if (ok) {
      onChanged();
      onClose();
    }
  };
  const onDelete = async () => {
    setConfirmDelete(false);
    if (await Native.hasPermission('android.permission.WRITE_CALL_LOG')) {
      await doDelete();
    } else if (await ask(P.WRITE_CALL_LOG)) {
      await doDelete();
    } else {
      needs.run(doDelete);
    }
  };

  return (
    <Sheet visible onClose={onClose}>
      <View style={{flexDirection: 'row', alignItems: 'center'}}>
        <Avatar name={who.name ?? '?'} uri={who.photo} size={48} />
        <View style={{flex: 1, marginLeft: 12}}>
          <Text style={{color: t.text, fontSize: 20}}>{who.title}</Text>
          {who.name && has ? <Text style={{color: t.sub}}>{formatNumber(rep.number)}</Text> : null}
          <Text style={{color: t.sub}}>{`${history.length} call${history.length === 1 ? '' : 's'}`}</Text>
        </View>
        {has ? <Btn label="Call" onPress={() => call(rep.number)} /> : null}
      </View>
      <View style={{flexDirection: 'row', justifyContent: 'space-evenly', marginVertical: 12}}>
        {has && !who.name ? <ActionIcon icon="👤" label="Add to contacts" onPress={() => Native.addToContacts(rep.number)} /> : null}
        {has ? <ActionIcon icon="✉️" label="Send message" onPress={() => Native.sendSms(rep.number)} /> : null}
        {has ? (
          <ActionIcon
            icon="⛔"
            label="Block number"
            onPress={() =>
              needs.run(async () => {
                toast((await Native.block(rep.number)) ? 'Number blocked' : "Couldn't block that number.");
              })
            }
          />
        ) : null}
        <ActionIcon icon="🗑️" label="Delete from history" onPress={() => setConfirmDelete(true)} />
      </View>
      {history.map(h => (
        <Row
          key={h.id}
          left={<Text style={{fontSize: 18, color: isMissed(h.type) ? t.missed : t.text}}>{typeIcon(h.type)}</Text>}
          title={typeLabel(h.type)}
          titleColor={isMissed(h.type) ? t.missed : undefined}
          subtitle={formatDateTime(h.date)}
          right={<Text style={{color: t.sub}}>{formatDuration(h.durationSec)}</Text>}
        />
      ))}
      <Dialog
        visible={confirmDelete}
        title="Delete these calls?"
        confirm="Delete"
        onConfirm={onDelete}
        onCancel={() => setConfirmDelete(false)}>
        <Text style={{color: t.text}}>This removes the calls from your call log.</Text>
      </Dialog>
      {needs.dialog}
    </Sheet>
  );
}

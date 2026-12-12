import React, {memo, useCallback, useDeferredValue, useEffect, useMemo, useRef, useState} from 'react';
import {FlatList, LayoutAnimation, Pressable, Text, TextInput, View} from 'react-native';
import {ActionIcon, Avatar, Dialog, Empty, IconBtn, PillTabs, Row, Section, SearchBar, Sheet} from '../components/ui';
import {CallTypeIcon} from '../components/CallTypeIcon';
import {SwipeRow} from '../components/SwipeRow';
import {LIST_PERF} from '../components/listPerf';
import {BAR_SPACE, useBar} from '../components/GlassBar';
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
import {CallEntry, CallGroup, groupCalls, isMissed, sameCaller, toRows, typeLabel} from '../logic/recents';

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

const HEADERS = {today: 'TODAY', yesterday: 'YESTERDAY', earlier: 'EARLIER'};
const smooth = () => LayoutAnimation.configureNext(LayoutAnimation.create(180, 'easeInEaseOut', 'opacity'));

export function RecentsScreen() {
  const {recents, index, reload} = useData();
  const {call} = useDial();
  const perm = usePermission(P.READ_CALL_LOG);
  const [missedOnly, setMissedOnly] = useState(false);
  const [query, setQuery] = useState('');
  const deferred = useDeferredValue(query);
  const [openId, setOpenId] = useState<number | null>(null);
  const [more, setMore] = useState<CallEntry | null>(null);

  const groups = useMemo(() => {
    const base = groupCalls(missedOnly ? recents.filter(r => isMissed(r.type)) : recents);
    const q = deferred.trim();
    if (!q) return base;
    const digits = digitsOnly(q).replace(/\D/g, '');
    return base.filter(g => {
      const who = resolve(g.latest, index);
      return (
        who.name?.toLowerCase().includes(q.toLowerCase()) === true ||
        (digits.length > 0 && digitsOnly(g.latest.number).includes(digits))
      );
    });
  }, [recents, missedOnly, deferred, index]);
  const rows = useMemo(() => toRows(groups, Date.now()), [groups]);

  // The shrunken tab bar's search button: jump to the top and open the keyboard on the search field.
  const {onScroll, searchSeq} = useBar();
  const listRef = useRef<FlatList<ReturnType<typeof toRows>[number]>>(null);
  const searchRef = useRef<TextInput>(null);
  useEffect(() => {
    if (!searchSeq) return;
    listRef.current?.scrollToOffset({offset: 0, animated: true});
    searchRef.current?.focus();
  }, [searchSeq]);

  const toggle = useCallback((id: number) => {
    smooth();
    setOpenId(cur => (cur === id ? null : id));
  }, []);

  return (
    <View style={{flex: 1}}>
      <SearchBar value={query} onChange={setQuery} placeholder="Search calls" inputRef={searchRef} />
      <PillTabs options={['All', 'Missed']} selected={missedOnly ? 1 : 0} onSelect={i => { smooth(); setMissedOnly(i === 1); }} />
      {!perm.granted ? (
        <PermissionCard
          title="Allow call-log access"
          body="Dialer needs permission to show your recent calls. It never leaves your phone."
          blocked={perm.blocked}
          onPress={perm.request}
        />
      ) : groups.length === 0 ? (
        <Empty text={query ? 'No calls match' : missedOnly ? 'No missed calls' : 'No recent calls'} />
      ) : (
        <FlatList
          {...LIST_PERF}
          ref={listRef}
          data={rows}
          extraData={openId}
          keyboardShouldPersistTaps="handled"
          onScroll={onScroll}
          scrollEventThrottle={32}
          contentContainerStyle={{paddingBottom: BAR_SPACE}}
          keyExtractor={r => (r.kind === 'header' ? `h-${r.bucket}` : `g-${r.group.latest.id}`)}
          renderItem={({item}) =>
            item.kind === 'header' ? (
              <Section title={HEADERS[item.bucket]} />
            ) : (
              <CallRow
                g={item.group}
                who={resolve(item.group.latest, index)}
                open={openId === item.group.latest.id}
                onToggle={toggle}
                onCall={call}
                onMore={setMore}
              />
            )
          }
        />
      )}
      <MoreSheet rep={more} onClose={() => setMore(null)} onChanged={reload} />
    </View>
  );
}

const CallRow = memo(function CallRow({
  g, who, open, onToggle, onCall, onMore,
}: {
  g: CallGroup; who: Who; open: boolean; onToggle: (id: number) => void; onCall: (n: string) => void; onMore: (c: CallEntry) => void;
}) {
  const t = useTheme();
  const c = g.latest;
  const missed = isMissed(c.type);
  const has = !isBlankNumber(c.number);
  const row = (
    <Row
      onPress={() => onToggle(c.id)}
      left={<Avatar name={who.name ?? '?'} uri={who.photo} size={44} />}
      title={who.title + (g.count > 1 ? ` (${g.count})` : '')}
      titleColor={missed ? t.missed : undefined}
      subtitle={
        <View style={{flexDirection: 'row', alignItems: 'center', marginTop: 2}}>
          <CallTypeIcon type={c.type} size={15} />
          <Text style={{color: missed ? t.missed : t.sub, fontSize: 13, marginLeft: 4}} numberOfLines={1}>
            {`${typeLabel(c.type)} · ${relativeTime(c.date)}${open && c.durationSec > 0 ? ` · ${formatDuration(c.durationSec)}` : ''}`}
          </Text>
        </View>
      }
      right={has && !open ? <IconBtn icon="phone" label={`Call ${who.title}`} color={t.green} onPress={() => onCall(c.number)} /> : undefined}
    />
  );
  if (!open) {
    return (
      <SwipeRow enabled={has} onSwipeRight={() => onCall(c.number)} onSwipeLeft={() => Native.sendSms(c.number)}>
        {row}
      </SwipeRow>
    );
  }
  return (
    <View style={{backgroundColor: t.surfaceAlt, borderRadius: 18, marginHorizontal: 8, marginVertical: 2, paddingBottom: 10}}>
      {row}
      <View style={{flexDirection: 'row', justifyContent: 'space-around'}}>
        <ActionIcon icon="phone" label="Call" color={t.green} disabled={!has} onPress={() => onCall(c.number)} />
        <ActionIcon icon="message" label="Message" disabled={!has} onPress={() => Native.sendSms(c.number)} />
        <ActionIcon icon="clock" label="History" onPress={() => onMore(c)} />
        <ActionIcon icon="more" label="More" onPress={() => onMore(c)} />
      </View>
    </View>
  );
});

/** History of one caller + less common actions (add contact, block, delete). */
function MoreSheet({rep, onClose, onChanged}: {rep: CallEntry | null; onClose: () => void; onChanged: () => void}) {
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
    const ok = await Native.deleteCallLog(history.map(h => h.id));
    toast(ok ? 'Deleted from history' : 'Allow call-log access in app settings to delete calls.');
    if (ok) {
      onChanged();
      onClose();
    }
  };
  const onDelete = async () => {
    setConfirmDelete(false);
    if ((await Native.hasPermission('android.permission.WRITE_CALL_LOG')) || (await ask(P.WRITE_CALL_LOG))) await doDelete();
    else needs.run(doDelete);
  };

  const action = (label: string, onPress: () => void, color?: string) => (
    <Pressable key={label} onPress={onPress} android_ripple={{color: t.surfaceAlt}} style={{paddingVertical: 14, paddingHorizontal: 4}}>
      <Text style={{color: color ?? t.text, fontSize: 16}}>{label}</Text>
    </Pressable>
  );

  return (
    <Sheet visible onClose={onClose}>
      <View style={{flexDirection: 'row', alignItems: 'center', marginBottom: 6}}>
        <Avatar name={who.name ?? '?'} uri={who.photo} size={48} />
        <View style={{flex: 1, marginLeft: 12}}>
          <Text style={{color: t.text, fontSize: 20}}>{who.title}</Text>
          <Text style={{color: t.sub}}>{`${history.length} call${history.length === 1 ? '' : 's'}`}</Text>
        </View>
        {has ? <IconBtn icon="phone" label="Call" color="#fff" bg={t.green} onPress={() => call(rep.number)} /> : null}
      </View>
      {has && !who.name ? action('Add to contacts', () => Native.addToContacts(rep.number)) : null}
      {has
        ? action('Block number', () =>
            needs.run(async () => {
              toast((await Native.block(rep.number)) ? 'Number blocked' : "Couldn't block that number.");
            }),
          )
        : null}
      {action('Delete from history', () => setConfirmDelete(true), t.red)}
      <Section title="HISTORY" />
      {history.map(h => (
        <Row
          key={h.id}
          left={<CallTypeIcon type={h.type} size={20} />}
          title={typeLabel(h.type)}
          titleColor={isMissed(h.type) ? t.missed : undefined}
          subtitle={formatDateTime(h.date)}
          right={<Text style={{color: t.sub}}>{h.durationSec > 0 ? formatDuration(h.durationSec) : '—'}</Text>}
        />
      ))}
      <Dialog visible={confirmDelete} title="Delete these calls?" confirm="Delete" onConfirm={onDelete} onCancel={() => setConfirmDelete(false)}>
        <Text style={{color: t.text}}>This removes the calls from your call log.</Text>
      </Dialog>
      {needs.dialog}
    </Sheet>
  );
}

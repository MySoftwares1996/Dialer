import React, {memo, useDeferredValue, useEffect, useMemo, useRef, useState} from 'react';
import {FlatList, LayoutAnimation, ScrollView, StyleSheet, Text, TextInput, View} from 'react-native';
import {Avatar, Chip, Confirm, ContextMenu, Empty, Glass, IconBtn, Row, SearchField, SheetAction} from '../components/ui';
import {CallTypeIcon} from '../components/CallTypeIcon';
import {SwipeRow} from '../components/Swipe';
import {LIST_PERF} from '../components/listPerf';
import {BAR_SPACE, useBar} from '../components/GlassBar';
import {PermissionCard} from './PermissionCard';
import {useContactUI} from '../contacts/ContactUI';
import {useData} from '../data';
import {useDial} from '../dialing';
import {Native} from '../native';
import {P, ask, usePermission} from '../permissions';
import {useNeedsDefault} from '../needsDefault';
import {toast} from '../toast';
import {Palette, useTheme} from '../theme';
import {ContactIndex} from '../logic/contacts';
import {formatNumber, digitsOnly, isBlankNumber} from '../logic/dial';
import {formatDuration, relativeTime} from '../logic/format';
import {useSpamFlags} from '../spamFlags';
import {spamReportUrl} from '../logic/spam';
import {CallEntry, CallGroup, bucketOf, groupCalls, isMissed, toRows, typeLabel} from '../logic/recents';

interface Who {
  title: string;
  name: string | null;
  photo: string | null;
  contactId: number | null;
}

function resolve(c: CallEntry, index: ContactIndex): Who {
  const contact = isBlankNumber(c.number) ? null : index.find(c.number);
  const name = contact?.name ?? c.name ?? null;
  const title = name ?? (isBlankNumber(c.number) ? 'Private number' : formatNumber(c.number));
  return {title, name, photo: contact?.photoUri ?? null, contactId: contact?.contactId ?? null};
}

const HEADERS = {today: 'Today', yesterday: 'Yesterday', earlier: 'Earlier'};
const FILTERS = ['All', 'Missed', 'Unknown'] as const;
const smooth = () => LayoutAnimation.configureNext(LayoutAnimation.create(180, 'easeInEaseOut', 'opacity'));

type Item = {kind: 'header'; bucket: keyof typeof HEADERS} | {kind: 'group'; group: CallGroup; first: boolean; last: boolean};

export function RecentsScreen() {
  const t = useTheme();
  const {recents, index, reload} = useData();
  const {call} = useDial();
  const contactUI = useContactUI();
  const needs = useNeedsDefault();
  const perm = usePermission(P.READ_CALL_LOG);
  const [filter, setFilter] = useState(0);
  const [query, setQuery] = useState('');
  const deferred = useDeferredValue(query);
  const [menu, setMenu] = useState<CallGroup | null>(null);
  const [del, setDel] = useState<CallGroup | null>(null);

  const groups = useMemo(() => {
    const base = groupCalls(
      filter === 1 ? recents.filter(r => isMissed(r.type)) : filter === 2 ? recents.filter(r => !isBlankNumber(r.number) && !index.find(r.number)) : recents,
    );
    const q = deferred.trim();
    if (!q) return base;
    const digits = digitsOnly(q).replace(/\D/g, '');
    return base.filter(g => {
      const who = resolve(g.latest, index);
      return who.name?.toLowerCase().includes(q.toLowerCase()) === true || (digits.length > 0 && digitsOnly(g.latest.number).includes(digits));
    });
  }, [recents, filter, deferred, index]);

  const items = useMemo<Item[]>(() => {
    const rows = toRows(groups, Date.now());
    return rows.map((r, i) =>
      r.kind === 'header'
        ? r
        : {kind: 'group', group: r.group, first: rows[i - 1]?.kind !== 'group', last: rows[i + 1]?.kind !== 'group'},
    );
  }, [groups]);

  const today = useMemo(() => {
    const now = Date.now();
    let calls = 0;
    let missed = 0;
    let talk = 0;
    for (const r of recents) {
      if (bucketOf(r.date, now) !== 'today') break; // newest first
      calls++;
      if (isMissed(r.type)) missed++;
      talk += r.durationSec;
    }
    return {calls, missed, talk};
  }, [recents]);
  const missedCount = useMemo(() => recents.filter(r => isMissed(r.type)).length, [recents]);

  // The shrunken tab bar's search button: jump to the top and open the keyboard on the search field.
  const {onScroll, searchSeq} = useBar();
  const listRef = useRef<FlatList<Item>>(null);
  const searchRef = useRef<TextInput>(null);
  useEffect(() => {
    if (!searchSeq) return;
    listRef.current?.scrollToOffset({offset: 0, animated: true});
    searchRef.current?.focus();
  }, [searchSeq]);

  const unknownNumbers = useMemo(() => {
    const out = new Set<string>();
    for (const r of items) {
      if (r.kind !== 'group' || out.size >= 300) continue;
      const c = r.group.latest;
      if (!isBlankNumber(c.number) && !resolve(c, index).name) out.add(c.number);
    }
    return [...out];
  }, [items, index]);
  const isSpam = useSpamFlags(unknownNumbers);

  const info = (g: CallGroup) => {
    const who = resolve(g.latest, index);
    if (who.contactId != null) contactUI.openContact(who.contactId);
    else contactUI.openNumber(g.latest.number, g.latest.name);
  };

  const doDelete = async (g: CallGroup) => {
    const ok = await Native.deleteCallLog(g.ids);
    toast(ok ? 'Deleted from Recents' : 'Allow call-log access in app settings to delete calls.');
    if (ok) {
      smooth();
      reload();
    }
  };
  const remove = async (g: CallGroup) => {
    if ((await Native.hasPermission(P.WRITE_CALL_LOG)) || (await ask(P.WRITE_CALL_LOG))) await doDelete(g);
    else needs.run(() => doDelete(g));
  };

  const header = (
    <View>
      <SearchField value={query} onChange={setQuery} placeholder="Search" inputRef={searchRef} style={{marginHorizontal: 16, marginTop: 6}} />
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{paddingHorizontal: 16, paddingVertical: 12, gap: 8}}>
        {FILTERS.map((f, i) => (
          <Chip
            key={f}
            label={f}
            icon={i === 1 ? 'missed' : i === 2 ? 'person' : undefined}
            count={i === 1 && missedCount > 0 ? missedCount : undefined}
            selected={filter === i}
            onPress={() => {
              smooth();
              setFilter(i);
            }}
          />
        ))}
      </ScrollView>
      {!query && filter === 0 && today.calls > 0 ? <TodayCard t={t} {...today} /> : null}
    </View>
  );

  return (
    <View style={{flex: 1}}>
      {!perm.granted ? (
        <PermissionCard title="Allow call-log access" body="Dialer needs permission to show your recent calls. It never leaves your phone." blocked={perm.blocked} onPress={perm.request} />
      ) : (
        <FlatList
          {...LIST_PERF}
          ref={listRef}
          data={items}
          keyboardShouldPersistTaps="handled"
          onScroll={onScroll}
          scrollEventThrottle={32}
          ListHeaderComponent={header}
          ListEmptyComponent={
            <Empty
              icon={filter === 1 ? 'missed' : 'clock'}
              title={query ? 'No Results' : filter === 1 ? 'No Missed Calls' : filter === 2 ? 'No Unknown Callers' : 'No Recents'}
              text={query ? `Nothing matches "${query.trim()}".` : 'Calls you make and receive appear here.'}
            />
          }
          contentContainerStyle={{paddingBottom: BAR_SPACE}}
          keyExtractor={r => (r.kind === 'header' ? `h-${r.bucket}` : `g-${r.group.latest.id}`)}
          renderItem={({item}) =>
            item.kind === 'header' ? (
              <Text style={{color: t.text, fontSize: 20, fontWeight: '700', marginHorizontal: 20, marginTop: 14, marginBottom: 8}} accessibilityRole="header">
                {HEADERS[item.bucket]}
              </Text>
            ) : (
              <CallRow
                t={t}
                g={item.group}
                first={item.first}
                last={item.last}
                who={resolve(item.group.latest, index)}
                spam={isSpam(item.group.latest.number)}
                onCall={call}
                onInfo={info}
                onMenu={setMenu}
                onDelete={setDel}
              />
            )
          }
        />
      )}
      <CallMenu group={menu} onClose={() => setMenu(null)} onInfo={info} onDelete={setDel} onBlock={n => needs.run(async () => toast((await Native.block(n)) ? 'Number blocked' : "Couldn't block that number."))} />
      <Confirm
        visible={del !== null}
        title={del && del.count > 1 ? `Delete these ${del.count} calls?` : 'Delete this call?'}
        message="They're removed from your call history."
        confirm="Delete"
        destructive
        onCancel={() => setDel(null)}
        onConfirm={() => {
          const g = del;
          setDel(null);
          if (g) remove(g);
        }}
      />
      {needs.dialog}
    </View>
  );
}

function TodayCard({t, calls, missed, talk}: {t: Palette; calls: number; missed: number; talk: number}) {
  const stat = (value: string, label: string, color: string) => (
    <View style={{flex: 1, alignItems: 'center'}}>
      <Text style={{color, fontSize: 24, fontWeight: '800', letterSpacing: -0.5, fontVariant: ['tabular-nums']}}>{value}</Text>
      <Text style={{color: t.sub, fontSize: 12.5, marginTop: 1}}>{label}</Text>
    </View>
  );
  return (
    <Glass radius={24} style={{marginHorizontal: 16, marginBottom: 4, paddingVertical: 16, flexDirection: 'row'}} accessible accessibilityLabel={`Today: ${calls} calls, ${missed} missed, talk time ${formatDuration(talk)}`}>
      {stat(String(calls), calls === 1 ? 'Call today' : 'Calls today', t.text)}
      <View style={{width: StyleSheet.hairlineWidth, backgroundColor: t.line}} />
      {stat(String(missed), 'Missed', missed > 0 ? t.red : t.text)}
      <View style={{width: StyleSheet.hairlineWidth, backgroundColor: t.line}} />
      {stat(talk > 0 ? formatDuration(talk) : '0s', 'Talk time', t.primary)}
    </Glass>
  );
}

const CallRow = memo(function CallRow({
  t, g, first, last, who, spam, onCall, onInfo, onMenu, onDelete,
}: {
  t: Palette; g: CallGroup; first: boolean; last: boolean; who: Who; spam: boolean;
  onCall: (n: string) => void; onInfo: (g: CallGroup) => void; onMenu: (g: CallGroup) => void; onDelete: (g: CallGroup) => void;
}) {
  const c = g.latest;
  const missed = isMissed(c.type);
  const has = !isBlankNumber(c.number);
  return (
    <View
      style={{
        marginHorizontal: 16, overflow: 'hidden', backgroundColor: t.solid,
        borderTopLeftRadius: first ? 22 : 0, borderTopRightRadius: first ? 22 : 0,
        borderBottomLeftRadius: last ? 22 : 0, borderBottomRightRadius: last ? 22 : 0,
      }}>
      <SwipeRow
        enabled={has}
        start={{icon: 'phoneFill', label: 'Call', color: t.green, onPress: () => onCall(c.number)}}
        end={[
          {icon: 'messageFill', label: 'Message', color: t.primary, onPress: () => Native.sendSms(c.number)},
          {icon: 'trash', label: 'Delete', color: t.red, onPress: () => onDelete(g)},
        ]}>
        <Row
          style={{backgroundColor: t.solid}}
          onPress={() => (has ? onCall(c.number) : onInfo(g))}
          onLongPress={() => onMenu(g)}
          left={<Avatar name={who.name} uri={who.photo} size={44} ring={missed ? t.red : undefined} />}
          title={who.title + (g.count > 1 ? ` (${g.count})` : '')}
          titleColor={missed ? t.missed : undefined}
          subtitle={
            <View style={{flexDirection: 'row', alignItems: 'center', marginTop: 2}}>
              <CallTypeIcon type={c.type} size={14} />
              <Text style={{color: missed ? t.missed : !who.name && spam ? t.orange : t.sub, fontSize: 13.5, marginLeft: 4, flexShrink: 1}} numberOfLines={1}>
                {who.name && has ? formatNumber(c.number) : !who.name && spam ? 'Suspected spam' : typeLabel(c.type)}
              </Text>
            </View>
          }
          right={
            <View style={{flexDirection: 'row', alignItems: 'center'}}>
              <Text style={{color: t.sub, fontSize: 13.5, marginRight: 2}}>{relativeTime(c.date)}</Text>
              <IconBtn icon="info" label={`Details for ${who.title}`} color={t.primary} size={22} onPress={() => onInfo(g)} />
            </View>
          }
        />
      </SwipeRow>
      {!last ? <View style={{position: 'absolute', left: 72, right: 0, bottom: 0, height: StyleSheet.hairlineWidth, backgroundColor: t.line}} /> : null}
    </View>
  );
});

/** Long-press menu: a preview of the call and everything you can do with it. */
function CallMenu({
  group, onClose, onInfo, onDelete, onBlock,
}: {
  group: CallGroup | null; onClose: () => void; onInfo: (g: CallGroup) => void; onDelete: (g: CallGroup) => void; onBlock: (n: string) => void;
}) {
  const t = useTheme();
  const {index} = useData();
  const {call} = useDial();
  const contactUI = useContactUI();
  // Keep the last group while the menu animates closed.
  const last = useRef<CallGroup | null>(null);
  if (group) last.current = group;
  const g = group ?? last.current;
  if (!g) return null;
  const c = g.latest;
  const who = resolve(c, index);
  const has = !isBlankNumber(c.number);
  const actions: SheetAction[] = has
    ? [
        {label: 'Call', icon: 'phoneFill', onPress: () => call(c.number)},
        {label: 'Message', icon: 'messageFill', onPress: () => Native.sendSms(c.number)},
        {label: 'Copy Number', icon: 'copy', onPress: () => Native.copyText(c.number).then(() => toast('Number copied')).catch(() => {})},
        who.contactId != null
          ? {label: 'Open Contact', icon: 'person', onPress: () => onInfo(g), divider: true}
          : {label: 'Add to Contacts', icon: 'userPlus', onPress: () => contactUI.offerAdd(c.number), divider: true},
        {label: 'Report Spam & Block', icon: 'block', destructive: true, onPress: () => onBlock(c.number), divider: true},
        {
          label: 'Share with Community List', icon: 'share',
          onPress: async () => {
            const v = await Native.version().catch(() => null);
            if (v) Native.openUrl(spamReportUrl(v.repo, c.number)).catch(() => {});
          },
        },
        {label: 'Delete from Recents', icon: 'trash', destructive: true, onPress: () => onDelete(g)},
      ]
    : [
        {label: 'Details', icon: 'info', onPress: () => onInfo(g)},
        {label: 'Delete from Recents', icon: 'trash', destructive: true, onPress: () => onDelete(g), divider: true},
      ];
  return (
    <ContextMenu
      visible={group !== null}
      onClose={onClose}
      actions={actions}
      preview={
        <View style={{flexDirection: 'row', alignItems: 'center', padding: 16}}>
          <Avatar name={who.name} uri={who.photo} size={54} />
          <View style={{flex: 1, marginLeft: 14}}>
            <Text style={{color: t.text, fontSize: 18, fontWeight: '700'}} numberOfLines={1}>{who.title}</Text>
            <View style={{flexDirection: 'row', alignItems: 'center', marginTop: 3}}>
              <CallTypeIcon type={c.type} size={14} />
              <Text style={{color: isMissed(c.type) ? t.red : t.sub, fontSize: 13.5, marginLeft: 4}} numberOfLines={1}>
                {`${typeLabel(c.type)} · ${relativeTime(c.date)}${c.durationSec > 0 ? ` · ${formatDuration(c.durationSec)}` : ''}`}
              </Text>
            </View>
          </View>
        </View>
      }
    />
  );
}

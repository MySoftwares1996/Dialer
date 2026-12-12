import React, {useCallback, useEffect, useState} from 'react';
import {ActivityIndicator, Pressable, ScrollView, Switch, Text, View} from 'react-native';
import {Btn, Card, CardTitle, Chip, Dialog, Muted, Row, Section} from '../components/ui';
import {Icon, IconName} from '../components/Icon';
import {Native, Sim, VersionInfo} from '../native';
import {loadPrefs, usePrefs} from '../prefs';
import {useTheme} from '../theme';
import {useUpdater} from '../updater';
import {toast} from '../toast';
import {toCsv} from '../logic/csv';
import {cleanReleaseNotes} from '../logic/releaseNotes';
import {formatBytes} from '../logic/format';
import {useData} from '../data';
import {RecordingsCard} from './RecordingsCard';
import {BlockedScreen} from './Blocked';

export type SettingsPage = 'calls' | 'recordings' | 'blocked' | 'updates' | 'display' | 'about';
export const PAGE_TITLES: Record<SettingsPage, string> = {
  calls: 'Calls',
  recordings: 'Recordings',
  blocked: 'Blocked numbers',
  updates: 'Updates',
  display: 'Display & sounds',
  about: 'About & help',
};

function Toggle({label, hint, value, onChange}: {label: string; hint?: string; value: boolean; onChange: (v: boolean) => void}) {
  const t = useTheme();
  return (
    <Pressable onPress={() => onChange(!value)} accessibilityRole="switch" accessibilityState={{checked: value}} android_ripple={{color: t.surfaceAlt}} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 12, paddingHorizontal: 18}}>
      <View style={{flex: 1, paddingRight: 8}}>
        <Text style={{color: t.text, fontSize: 16}}>{label}</Text>
        {hint ? <Muted style={{marginTop: 2}}>{hint}</Muted> : null}
      </View>
      <Switch value={value} onValueChange={onChange} trackColor={{true: t.primary, false: t.line}} thumbColor="#fff" />
    </Pressable>
  );
}

function Entry({icon, color, title, sub, onPress}: {icon: IconName; color: string; title: string; sub?: string; onPress: () => void}) {
  const t = useTheme();
  return (
    <Pressable onPress={onPress} android_ripple={{color: t.surfaceAlt}} accessibilityRole="button" accessibilityLabel={title} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 14, paddingHorizontal: 18}}>
      <View style={{width: 40, height: 40, borderRadius: 12, backgroundColor: color, alignItems: 'center', justifyContent: 'center', marginRight: 16}}>
        <Icon name={icon} size={21} color="#fff" />
      </View>
      <View style={{flex: 1}}>
        <Text style={{color: t.text, fontSize: 16}}>{title}</Text>
        {sub ? <Muted style={{marginTop: 2}}>{sub}</Muted> : null}
      </View>
      <Icon name="chevron" size={20} color={t.sub} />
    </Pressable>
  );
}

export function SettingsScreen({page, onPage}: {page: SettingsPage | null; onPage: (p: SettingsPage) => void}) {
  const t = useTheme();
  const [ver, setVer] = useState<VersionInfo | null>(null);
  const [isDefault, setIsDefault] = useState(true);

  const refresh = useCallback(async () => {
    await loadPrefs();
    setIsDefault(await Native.isDefaultDialer().catch(() => true));
  }, []);
  useEffect(() => {
    refresh();
    Native.version().then(setVer).catch(() => {});
  }, [refresh]);

  switch (page) {
    case 'calls':
      return <CallsPage />;
    case 'recordings':
      return <RecordingsPage />;
    case 'blocked':
      return <BlockedScreen />;
    case 'updates':
      return <UpdatesPage ver={ver} />;
    case 'display':
      return <DisplayPage />;
    case 'about':
      return <AboutPage ver={ver} />;
  }

  return (
    <ScrollView contentContainerStyle={{paddingBottom: 24}}>
      {!isDefault ? (
        <Card style={{margin: 16}}>
          <CardTitle>Make Dialer your phone app</CardTitle>
          <Muted style={{marginBottom: 10}}>Needed to answer calls, record them and block numbers.</Muted>
          <View style={{flexDirection: 'row'}}>
            <Btn label="Make default" onPress={async () => { await Native.requestDefaultDialer(); refresh(); }} />
          </View>
        </Card>
      ) : null}
      <Entry icon="phone" color={t.green} title="Calls" sub="Default SIM, flash, flip to silence, ringtone" onPress={() => onPage('calls')} />
      <Entry icon="record" color={t.red} title="Recordings" sub="Saved calls, auto-delete" onPress={() => onPage('recordings')} />
      <Entry icon="block" color="#6B5BD2" title="Blocked numbers" onPress={() => onPage('blocked')} />
      <Entry icon="download" color="#0A84C6" title="Updates" sub={ver ? `Version ${ver.name}` : undefined} onPress={() => onPage('updates')} />
      <Entry icon="sun" color="#B7791F" title="Display & sounds" sub="Theme, keypad tones, larger buttons" onPress={() => onPage('display')} />
      <Entry icon="info" color="#5A5F7D" title="About & help" sub="Version, crash report, export calls" onPress={() => onPage('about')} />
    </ScrollView>
  );
}

function CallsPage() {
  const {get, set} = usePrefs();
  const [sims, setSims] = useState<Sim[]>([]);
  useEffect(() => {
    Native.sims().then(setSims).catch(() => {});
  }, []);
  return (
    <ScrollView contentContainerStyle={{paddingBottom: 24}}>
      {sims.length > 1 ? (
        <View style={{paddingHorizontal: 18, paddingVertical: 8}}>
          <Muted>Default SIM for calls</Muted>
          <View style={{flexDirection: 'row', flexWrap: 'wrap'}}>
            <Chip label="Ask every time" selected={!get('default_sim')} onPress={() => set('default_sim', null)} />
            {sims.map((sim, i) => (
              <Chip key={sim.id} label={`SIM ${i + 1} · ${sim.label}`} selected={get('default_sim') === sim.id} onPress={() => set('default_sim', sim.id)} />
            ))}
          </View>
        </View>
      ) : null}
      <Toggle label="Flash LED when ringing" value={get('flash_ring')} onChange={v => set('flash_ring', v)} />
      <Toggle label="Flip to silence" hint="Turn the phone face-down to silence a ringing call." value={get('flip_silence')} onChange={v => set('flip_silence', v)} />
      <Toggle label="Keep screen on during calls" value={get('keep_screen')} onChange={v => set('keep_screen', v)} />
      <Toggle label="Speak caller name" hint="Reads the caller's name aloud when ringing." value={get('speak_caller')} onChange={v => set('speak_caller', v)} />
      <Row title="Ringtone & vibration" subtitle="Opens system sound settings" onPress={() => Native.openSoundSettings()} />
    </ScrollView>
  );
}

function RecordingsPage() {
  const {get, set} = usePrefs();
  return (
    <ScrollView contentContainerStyle={{paddingBottom: 24}}>
      <Toggle label="Ask before every recording" hint="Otherwise the reminder shows only the first time." value={get('ask_record')} onChange={v => set('ask_record', v)} />
      <View style={{paddingHorizontal: 12}}>
        <RecordingsCard />
      </View>
    </ScrollView>
  );
}

function DisplayPage() {
  const {get, set} = usePrefs();
  return (
    <ScrollView contentContainerStyle={{paddingBottom: 24}}>
      <Section title="THEME" />
      <View style={{flexDirection: 'row', paddingHorizontal: 18}}>
        {['System', 'Dark', 'Light'].map((l, i) => (
          <Chip key={l} label={l} selected={get('theme_mode') === i} onPress={() => set('theme_mode', i)} />
        ))}
      </View>
      <Section title="KEYPAD" />
      <Toggle label="Dial tones" value={get('dial_tones')} onChange={v => set('dial_tones', v)} />
      <Toggle label="Vibrate on key press" value={get('dial_vibrate')} onChange={v => set('dial_vibrate', v)} />
      <Section title="CALL SCREEN" />
      <Toggle label="Larger call buttons" value={get('big_buttons')} onChange={v => set('big_buttons', v)} />
    </ScrollView>
  );
}

function UpdatesPage({ver}: {ver: VersionInfo | null}) {
  const t = useTheme();
  const {get, set} = usePrefs();
  const up = useUpdater();
  const s = up.state;
  const lastError = get('update_error') as string | null;
  const skipped = get('skipped_version') as string | null;
  const info = 'info' in s ? s.info : undefined;

  return (
    <ScrollView contentContainerStyle={{padding: 16, paddingBottom: 24}}>
      <Card>
        <CardTitle>{`Installed: ${ver?.name ?? '…'}`}</CardTitle>
        {skipped ? <Muted>{`Skipping version ${skipped}`}</Muted> : null}
        {lastError ? <Text style={{color: t.red, marginTop: 6}}>{lastError}</Text> : null}
        {s.kind === 'checking' ? <ActivityIndicator color={t.primary} style={{marginTop: 12}} /> : null}
        {s.kind === 'uptodate' ? <Text style={{color: t.green, marginTop: 8}}>You're on the latest version.</Text> : null}
        {info ? (
          <View style={{marginTop: 10}}>
            <Text style={{color: t.text, fontSize: 16, fontWeight: '600'}}>{`Version ${info.version} · ${formatBytes(info.sizeBytes)}`}</Text>
            <Muted style={{marginTop: 6}}>{cleanReleaseNotes(info.notes) || 'Bug fixes and improvements.'}</Muted>
          </View>
        ) : null}
        {s.kind === 'downloading' ? (
          <View style={{marginTop: 12}}>
            <View style={{height: 8, borderRadius: 4, backgroundColor: t.line, overflow: 'hidden'}}>
              <View style={{height: 8, width: `${Math.round(s.progress * 100)}%`, backgroundColor: t.primary}} />
            </View>
            <Muted style={{marginTop: 4}}>{`Downloading… ${Math.round(s.progress * 100)}%`}</Muted>
          </View>
        ) : null}
        {s.kind === 'needsPermission' ? (
          <View style={{marginTop: 10}}>
            <Muted>Allow Dialer to install updates, then come back here.</Muted>
            <View style={{flexDirection: 'row', marginTop: 8}}>
              <Btn label="Allow installs" onPress={up.allowInstalls} />
            </View>
          </View>
        ) : null}
        {s.kind === 'error' ? <Text style={{color: t.red, marginTop: 8}}>{s.message}</Text> : null}
        <View style={{flexDirection: 'row', flexWrap: 'wrap', marginTop: 12}}>
          {info && (s.kind === 'available' || s.kind === 'error') ? (
            <>
              <Btn label={s.kind === 'error' ? 'Try again' : 'Update now'} onPress={() => up.install(info)} />
              <Btn kind="text" label="Skip this version" onPress={() => up.skip(info)} />
            </>
          ) : s.kind !== 'checking' && s.kind !== 'downloading' ? (
            <Btn kind="tonal" label="Check for updates" onPress={up.check} />
          ) : null}
        </View>
      </Card>
      <Toggle label="Update automatically" hint="Checks in the background about once a day." value={get('auto_update')} onChange={v => { set('auto_update', v); Native.rescheduleUpdates(); }} />
      <Toggle label="Allow on mobile data" value={get('update_mobile')} onChange={v => { set('update_mobile', v); Native.rescheduleUpdates(); }} />
    </ScrollView>
  );
}

function AboutPage({ver}: {ver: VersionInfo | null}) {
  const t = useTheme();
  const {recents, index} = useData();
  const [crash, setCrash] = useState<string | null>(null);
  const [licences, setLicences] = useState(false);
  useEffect(() => {
    Native.lastCrash().then(setCrash).catch(() => {});
  }, []);
  const exportCsv = async () => {
    if (recents.length === 0) return toast('No calls to export');
    await Native.shareCsv(toCsv(recents, c => c.name ?? index.find(c.number)?.name ?? null));
  };
  return (
    <ScrollView contentContainerStyle={{paddingBottom: 24}}>
      <View style={{alignItems: 'center', paddingVertical: 20}}>
        <View style={{width: 72, height: 72, borderRadius: 20, backgroundColor: '#0A84C6', alignItems: 'center', justifyContent: 'center'}}>
          <Icon name="phone" size={36} color="#fff" />
        </View>
        <Text style={{color: t.text, fontSize: 22, marginTop: 10}}>Dialer</Text>
        <Muted>{`Version ${ver?.name ?? ''} (${ver?.code ?? ''}) · Android API ${ver?.sdk ?? ''}`}</Muted>
      </View>
      <Row title="Export call history (CSV)" subtitle="Share a spreadsheet of your recent calls" onPress={exportCsv} />
      <Row title="Source code" subtitle={ver ? `github.com/${ver.repo}` : undefined} onPress={() => ver && Native.openUrl(`https://github.com/${ver.repo}`)} />
      <Row title="Open-source licences" onPress={() => setLicences(true)} />
      <Row title="App permissions & battery" onPress={() => Native.openAppSettings()} />
      <Section title="CRASH REPORT" />
      {crash ? (
        <Card style={{marginHorizontal: 16}}>
          <Muted>{crash.split('\n').slice(0, 4).join('\n')}</Muted>
          <View style={{flexDirection: 'row', marginTop: 8}}>
            <Btn kind="tonal" label="Share" onPress={() => Native.shareCrash()} />
            <Btn kind="text" label="Clear" onPress={async () => { await Native.clearCrash(); setCrash(null); }} />
          </View>
        </Card>
      ) : (
        <Muted style={{paddingHorizontal: 18, paddingVertical: 8}}>No crashes recorded.</Muted>
      )}
      <Dialog visible={licences} title="Open-source licences" cancel="Close" onCancel={() => setLicences(false)}>
        <Text style={{color: t.text}}>React Native, React, Hermes (MIT) · react-native-svg (MIT) · AndroidX, Kotlin coroutines (Apache 2.0)</Text>
      </Dialog>
    </ScrollView>
  );
}

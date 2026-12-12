import React, {useCallback, useEffect, useState} from 'react';
import {ActivityIndicator, Pressable, ScrollView, Switch, Text, View} from 'react-native';
import {Btn, Card, CardTitle, Chip, Dialog, Muted, Row, Section} from '../components/ui';
import {Native, Sim, VersionInfo} from '../native';
import {loadPrefs, usePrefs} from '../prefs';
import {useTheme} from '../theme';
import {useUpdater} from '../updater';
import {useNeedsDefault} from '../needsDefault';
import {toast} from '../toast';
import {toCsv} from '../logic/csv';
import {cleanReleaseNotes} from '../logic/releaseNotes';
import {formatBytes} from '../logic/format';
import {useData} from '../data';
import {RecordingsCard} from './RecordingsCard';

function Toggle({label, hint, value, onChange}: {label: string; hint?: string; value: boolean; onChange: (v: boolean) => void}) {
  const t = useTheme();
  return (
    <Pressable onPress={() => onChange(!value)} accessibilityRole="switch" accessibilityState={{checked: value}} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 8}}>
      <View style={{flex: 1, paddingRight: 8}}>
        <Text style={{color: t.text, fontSize: 15}}>{label}</Text>
        {hint ? <Muted>{hint}</Muted> : null}
      </View>
      <Switch value={value} onValueChange={onChange} trackColor={{true: t.primary, false: t.line}} thumbColor="#fff" />
    </Pressable>
  );
}

export function SettingsScreen({onOpenBlocked}: {onOpenBlocked: () => void}) {
  const t = useTheme();
  const {get, set} = usePrefs();
  const {recents, index} = useData();
  const needs = useNeedsDefault();
  const up = useUpdater();
  const [ver, setVer] = useState<VersionInfo | null>(null);
  const [isDefault, setIsDefault] = useState(true);
  const [sims, setSims] = useState<Sim[]>([]);
  const [crash, setCrash] = useState<string | null>(null);
  const [about, setAbout] = useState(false);

  const refresh = useCallback(async () => {
    await loadPrefs();
    setIsDefault(await Native.isDefaultDialer().catch(() => true));
    setSims(await Native.sims().catch(() => []));
    setCrash(await Native.lastCrash().catch(() => null));
  }, []);
  useEffect(() => {
    refresh();
    Native.version().then(setVer).catch(() => {});
  }, [refresh]);

  const lastError = get('update_error') as string | null;
  const skipped = get('skipped_version') as string | null;
  const s = up.state;

  const updateBody = () => {
    switch (s.kind) {
      case 'checking':
        return <ActivityIndicator color={t.primary} />;
      case 'uptodate':
        return <Muted>You're on the latest version.</Muted>;
      case 'available':
      case 'needsPermission':
      case 'error':
      case 'downloading': {
        const info = 'info' in s ? s.info : undefined;
        return (
          <View>
            {info ? (
              <>
                <Text style={{color: t.text}}>{`Version ${info.version} · ${formatBytes(info.sizeBytes)}`}</Text>
                <Muted style={{marginVertical: 6}}>{cleanReleaseNotes(info.notes) || 'Bug fixes and improvements.'}</Muted>
              </>
            ) : null}
            {s.kind === 'downloading' ? (
              <View>
                <View style={{height: 6, borderRadius: 3, backgroundColor: t.line, overflow: 'hidden'}}>
                  <View style={{height: 6, width: `${Math.round(s.progress * 100)}%`, backgroundColor: t.primary}} />
                </View>
                <Muted style={{marginTop: 4}}>{`Downloading… ${Math.round(s.progress * 100)}%`}</Muted>
              </View>
            ) : null}
            {s.kind === 'needsPermission' ? (
              <>
                <Muted>Allow Dialer to install updates, then come back.</Muted>
                <View style={{flexDirection: 'row', marginTop: 8}}>
                  <Btn label="Allow installs" onPress={up.allowInstalls} />
                </View>
              </>
            ) : null}
            {s.kind === 'error' ? <Text style={{color: t.red, marginVertical: 4}}>{s.message}</Text> : null}
            {info && (s.kind === 'available' || s.kind === 'error') ? (
              <View style={{flexDirection: 'row', marginTop: 8}}>
                <Btn label={s.kind === 'error' ? 'Retry' : 'Update now'} onPress={() => up.install(info)} />
                <Btn kind="text" label="Skip this version" onPress={() => up.skip(info)} />
              </View>
            ) : null}
          </View>
        );
      }
      default:
        return null;
    }
  };

  const exportCsv = async () => {
    if (recents.length === 0) return toast('No calls to export');
    await Native.shareCsv(toCsv(recents, c => c.name ?? index.find(c.number)?.name ?? null));
  };

  return (
    <ScrollView contentContainerStyle={{padding: 16, paddingBottom: 120}}>
      {!isDefault ? (
        <Card style={{marginBottom: 12}}>
          <CardTitle>Default phone app</CardTitle>
          <Muted style={{marginBottom: 8}}>Make Dialer your default to answer calls, record them, and block numbers.</Muted>
          <View style={{flexDirection: 'row'}}>
            <Btn label="Make default" onPress={async () => { await Native.requestDefaultDialer(); refresh(); }} />
          </View>
        </Card>
      ) : null}

      <Card style={{marginBottom: 12}}>
        <CardTitle>Updates</CardTitle>
        <Muted style={{marginBottom: 8}}>{`Installed: ${ver?.name ?? '…'}`}{skipped ? `  ·  skipping ${skipped}` : ''}</Muted>
        {lastError ? <Text style={{color: t.red, marginBottom: 6}}>{lastError}</Text> : null}
        {updateBody()}
        {s.kind !== 'checking' && s.kind !== 'downloading' ? (
          <View style={{flexDirection: 'row', marginTop: 8}}>
            <Btn kind="tonal" label="Check for updates" onPress={up.check} />
          </View>
        ) : null}
        <Toggle
          label="Update automatically"
          hint="Checks in the background about once a day."
          value={get('auto_update')}
          onChange={v => { set('auto_update', v); Native.rescheduleUpdates(); }}
        />
        <Toggle label="Allow on mobile data" value={get('update_mobile')} onChange={v => { set('update_mobile', v); Native.rescheduleUpdates(); }} />
      </Card>

      <Section title="CALLS" />
      {sims.length > 1 ? (
        <View style={{marginVertical: 6}}>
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
      <Row title="Ringtone & vibration" subtitle="Opens system sound settings" onPress={() => Native.openSoundSettings()} />
      <Row title="Blocked numbers" onPress={onOpenBlocked} />

      <Section title="ACCESSIBILITY" />
      <Toggle label="Larger call buttons" value={get('big_buttons')} onChange={v => set('big_buttons', v)} />
      <Toggle label="Speak caller name" hint="Reads the caller's name aloud when ringing." value={get('speak_caller')} onChange={v => set('speak_caller', v)} />

      <Section title="APPEARANCE" />
      <View style={{flexDirection: 'row'}}>
        {['System', 'Dark', 'Light'].map((l, i) => (
          <Chip key={l} label={l} selected={get('theme_mode') === i} onPress={() => set('theme_mode', i)} />
        ))}
      </View>
      <Toggle label="Dial tones" value={get('dial_tones')} onChange={v => set('dial_tones', v)} />
      <Toggle label="Vibrate on keypress" value={get('dial_vibrate')} onChange={v => set('dial_vibrate', v)} />

      <Section title="RECORDINGS" />
      <Toggle label="Ask before every recording" hint="Otherwise the reminder shows only the first time." value={get('ask_record')} onChange={v => set('ask_record', v)} />
      <RecordingsCard />

      <Section title="DATA" />
      <Row title="Export call history (CSV)" subtitle="Share a spreadsheet of your recent calls" onPress={exportCsv} />

      <Section title="DIAGNOSTICS" />
      {crash ? (
        <Card>
          <CardTitle>Last crash</CardTitle>
          <Muted>{crash.split('\n').slice(0, 3).join('\n')}</Muted>
          <View style={{flexDirection: 'row', marginTop: 8}}>
            <Btn kind="tonal" label="Share" onPress={() => Native.shareCrash()} />
            <Btn kind="text" label="Clear" onPress={async () => { await Native.clearCrash(); setCrash(null); }} />
          </View>
        </Card>
      ) : (
        <Muted style={{paddingVertical: 8}}>No crashes recorded.</Muted>
      )}
      <Row title="App settings" subtitle="Permissions and battery" onPress={() => Native.openAppSettings()} />
      <Row title="About" onPress={() => setAbout(true)} />

      <Dialog visible={about} title="Dialer" confirm="Source" onConfirm={() => ver && Native.openUrl(`https://github.com/${ver.repo}`)} cancel="Close" onCancel={() => setAbout(false)}>
        <Text style={{color: t.text}}>{`Version ${ver?.name ?? ''} (${ver?.code ?? ''})\nAndroid API ${ver?.sdk ?? ''}\nBuilt with React Native and a native Kotlin call engine.`}</Text>
      </Dialog>
      {needs.dialog}
    </ScrollView>
  );
}

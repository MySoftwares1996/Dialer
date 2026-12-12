import React, {useCallback, useEffect, useState} from 'react';
import {Text, View} from 'react-native';
import {Btn, Card, CardTitle, Chip, Dialog, Muted, Row} from '../components/ui';
import {Native, RecordingFile} from '../native';
import {usePrefs} from '../prefs';
import {formatBytes, relativeTime} from '../logic/format';
import {useTheme} from '../theme';

const RETENTION: [string, number][] = [['Keep forever', 0], ['30 days', 30], ['90 days', 90], ['1 year', 365]];

export function RecordingsCard() {
  const t = useTheme();
  const {get, set} = usePrefs();
  const [files, setFiles] = useState<RecordingFile[]>([]);
  const [del, setDel] = useState<RecordingFile | null>(null);
  const load = useCallback(() => Native.recordings().then(setFiles).catch(() => {}), []);
  useEffect(() => {
    load();
  }, [load]);
  const total = files.reduce((a, f) => a + f.size, 0);

  return (
    <Card style={{marginTop: 4}}>
      <CardTitle>{`${files.length} recording${files.length === 1 ? '' : 's'} · ${formatBytes(total)}`}</CardTitle>
      <Muted>Auto-delete after</Muted>
      <View style={{flexDirection: 'row', flexWrap: 'wrap', marginBottom: 6}}>
        {RETENTION.map(([l, d]) => (
          <Chip
            key={d}
            label={l}
            selected={get('retention_days') === d}
            onPress={() => {
              set('retention_days', d);
              Native.purgeRecordings().then(load).catch(() => {});
            }}
          />
        ))}
      </View>
      {files.length === 0 ? <Muted>Recordings you make during calls appear here.</Muted> : null}
      {files.map(f => (
        <Row
          key={f.name}
          title={f.name.replace(/\.[^.]+$/, '')}
          subtitle={`${relativeTime(f.modified)} · ${formatBytes(f.size)}`}
          onPress={() => Native.openRecording(f.name, false)}
          right={
            <View style={{flexDirection: 'row'}}>
              <Btn kind="text" label="Share" onPress={() => Native.openRecording(f.name, true)} />
              <Btn kind="text" label="Delete" onPress={() => setDel(f)} />
            </View>
          }
        />
      ))}
      <Dialog
        visible={del !== null}
        title="Delete recording?"
        confirm="Delete"
        onConfirm={async () => {
          if (del) await Native.deleteRecording(del.name);
          setDel(null);
          load();
        }}
        onCancel={() => setDel(null)}>
        <Text style={{color: t.text}}>{del?.name}</Text>
      </Dialog>
    </Card>
  );
}

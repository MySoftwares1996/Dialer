import React, {useState} from 'react';
import {ActivityIndicator, Text, View} from 'react-native';
import {Btn} from '../components/ui';
import {Icon} from '../components/Icon';
import {Native} from '../native';
import {STARTUP, askAll} from '../permissions';
import {setPref} from '../prefs';
import {useTheme} from '../theme';

/** First-run setup, shown once: explains why, then asks for the default-dialer role and permissions together. */
export function Welcome({onDone}: {onDone: () => void}) {
  const t = useTheme();
  const [busy, setBusy] = useState(false);
  const finish = () => {
    setPref('onboarded', true);
    onDone();
  };
  const start = async () => {
    setBusy(true);
    try {
      await Native.requestDefaultDialer().catch(() => false);
      await askAll(STARTUP);
    } finally {
      setBusy(false);
      finish();
    }
  };
  const step = (n: number, title: string, body: string) => (
    <View style={{flexDirection: 'row', paddingHorizontal: 28, paddingVertical: 10}}>
      <View style={{width: 30, height: 30, borderRadius: 15, backgroundColor: t.primary + '33', alignItems: 'center', justifyContent: 'center', marginRight: 14}}>
        <Text style={{color: t.primary, fontWeight: '700'}}>{n}</Text>
      </View>
      <View style={{flex: 1}}>
        <Text style={{color: t.text, fontSize: 16, fontWeight: '600'}}>{title}</Text>
        <Text style={{color: t.sub, marginTop: 2}}>{body}</Text>
      </View>
    </View>
  );
  return (
    <View style={{flex: 1, backgroundColor: t.bg, justifyContent: 'space-between'}}>
      <View>
        <View style={{alignItems: 'center', paddingTop: 72, paddingBottom: 24}}>
          <View style={{width: 92, height: 92, borderRadius: 26, backgroundColor: '#0A84C6', alignItems: 'center', justifyContent: 'center'}}>
            <Icon name="phone" size={46} color="#fff" />
          </View>
          <Text style={{color: t.text, fontSize: 28, marginTop: 20}}>Welcome to Dialer</Text>
          <Text style={{color: t.sub, marginTop: 6, fontSize: 15}}>Two quick steps and you're ready.</Text>
        </View>
        {step(1, 'Make Dialer your phone app', 'So it can show the call screen, record calls and block numbers.')}
        {step(2, 'Allow contacts & call history', 'Names and recent calls stay on your phone.')}
      </View>
      <View style={{padding: 24}}>
        {busy ? <ActivityIndicator color={t.primary} /> : <Btn label="Get started" onPress={start} style={{paddingVertical: 15, borderRadius: 28}} />}
        <Btn kind="text" label="Not now" onPress={finish} style={{marginTop: 8}} />
      </View>
    </View>
  );
}

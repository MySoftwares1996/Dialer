import React, {createContext, useCallback, useContext, useMemo, useState} from 'react';
import {Pressable, Text, View} from 'react-native';
import {Dialog, Chip} from './components/ui';
import {Native, Sim} from './native';
import {getPref, setPref} from './prefs';
import {useTheme} from './theme';

interface DialCtx {
  call: (number: string) => void;
  voicemail: () => void;
}
const Ctx = createContext<DialCtx>({call: () => {}, voicemail: () => {}});
export const useDial = () => useContext(Ctx);

/** Placing calls: on dual-SIM phones asks which SIM unless a default is saved (never for emergency numbers). */
export function DialProvider({children}: {children: React.ReactNode}) {
  const t = useTheme();
  const [pending, setPending] = useState<{number: string; sims: Sim[]} | null>(null);
  const [always, setAlways] = useState(false);

  const call = useCallback(async (number: string) => {
    if (!number.trim()) return;
    try {
      const sims = await Native.sims();
      if (sims.length < 2 || (await Native.isEmergency(number))) {
        await Native.placeCall(number, null);
        return;
      }
      const saved = getPref('default_sim');
      if (saved && sims.some(s => s.id === saved)) await Native.placeCall(number, saved);
      else setPending({number, sims});
    } catch {
      await Native.placeCall(number, null).catch(() => {});
    }
  }, []);

  const voicemail = useCallback(() => {
    Native.placeVoicemail().catch(() => {});
  }, []);

  const value = useMemo(() => ({call, voicemail}), [call, voicemail]);
  const pick = (sim: Sim) => {
    if (always) setPref('default_sim', sim.id);
    Native.placeCall(pending!.number, sim.id).catch(() => {});
    setPending(null);
    setAlways(false);
  };

  return (
    <Ctx.Provider value={value}>
      {children}
      <Dialog visible={pending !== null} title="Call with" onCancel={() => setPending(null)}>
        {pending?.sims.map((sim, i) => (
          <Pressable key={sim.id} onPress={() => pick(sim)} style={{flexDirection: 'row', alignItems: 'center', paddingVertical: 10}}>
            <View style={{width: 32, height: 32, borderRadius: 8, backgroundColor: i === 0 ? t.green : t.accent, alignItems: 'center', justifyContent: 'center', marginRight: 12}}>
              <Text style={{color: '#fff', fontWeight: '700'}}>{i + 1}</Text>
            </View>
            <View>
              <Text style={{color: t.text}}>{`SIM ${i + 1} · ${sim.label}`}</Text>
              {sim.number && sim.number.length > 4 ? <Text style={{color: t.sub, fontSize: 13}}>{`•••• ${sim.number.slice(-4)}`}</Text> : null}
            </View>
          </Pressable>
        ))}
        <View style={{flexDirection: 'row'}}>
          <Chip label={always ? '✓ Always use this SIM' : 'Always use this SIM'} selected={always} onPress={() => setAlways(a => !a)} />
        </View>
      </Dialog>
    </Ctx.Provider>
  );
}

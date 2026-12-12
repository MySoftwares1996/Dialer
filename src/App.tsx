import React, {useEffect, useState} from 'react';
import {BackHandler, Pressable, SafeAreaView, StatusBar, Text, View} from 'react-native';
import {DataProvider} from './data';
import {DialProvider} from './dialing';
import {useCallState} from './calls';
import {Native, onNative} from './native';
import {STARTUP, askAll} from './permissions';
import {loadPrefs} from './prefs';
import {useTheme} from './theme';
import {FavouritesScreen} from './screens/Favourites';
import {RecentsScreen} from './screens/Recents';
import {ContactsScreen} from './screens/Contacts';
import {KeypadScreen} from './screens/Keypad';
import {SettingsScreen} from './screens/Settings';
import {BlockedScreen} from './screens/Blocked';
import {formatNumber, isBlankNumber} from './logic/dial';

export const TAB = {FAVOURITES: 0, RECENTS: 1, CONTACTS: 2, KEYPAD: 3, SETTINGS: 4, BLOCKED: 5};
const NAV: [number, string, string][] = [
  [TAB.FAVOURITES, '★', 'Favourites'],
  [TAB.RECENTS, '🕘', 'Recents'],
  [TAB.CONTACTS, '👤', 'Contacts'],
  [TAB.KEYPAD, '⌨️', 'Keypad'],
];
const TITLES = ['Favourites', 'Recents', 'Contacts', 'Keypad', 'Settings', 'Blocked numbers'];

interface LaunchProps {
  dial?: string;
  tab?: number;
}

export default function App(props: LaunchProps) {
  return (
    <DataProvider>
      <DialProvider>
        <Main {...props} />
      </DialProvider>
    </DataProvider>
  );
}

function Main({dial, tab}: LaunchProps) {
  const t = useTheme();
  const {ui} = useCallState();
  const [current, setCurrent] = useState(dial ? TAB.KEYPAD : tab != null && tab >= 0 ? tab : TAB.RECENTS);
  const [dialReq, setDialReq] = useState(dial ? {number: dial, seq: 1} : undefined);

  useEffect(() => {
    loadPrefs();
    askAll(STARTUP);
    const off = onNative<{dial: string | null; tab: number}>('newIntent', v => {
      if (!v) return;
      if (v.dial) {
        const n = v.dial;
        setDialReq(r => ({number: n, seq: (r?.seq ?? 0) + 1}));
        setCurrent(TAB.KEYPAD);
      } else if (v.tab >= 0) setCurrent(v.tab);
    });
    return off;
  }, []);

  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (current === TAB.RECENTS) return false;
      setCurrent(current === TAB.BLOCKED ? TAB.SETTINGS : TAB.RECENTS);
      return true;
    });
    return () => sub.remove();
  }, [current]);

  const screen = () => {
    switch (current) {
      case TAB.FAVOURITES:
        return <FavouritesScreen onOpenContacts={() => setCurrent(TAB.CONTACTS)} />;
      case TAB.CONTACTS:
        return <ContactsScreen />;
      case TAB.KEYPAD:
        return <KeypadScreen request={dialReq} />;
      case TAB.SETTINGS:
        return <SettingsScreen onOpenBlocked={() => setCurrent(TAB.BLOCKED)} />;
      case TAB.BLOCKED:
        return <BlockedScreen />;
      default:
        return <RecentsScreen />;
    }
  };

  const sub = current === TAB.SETTINGS || current === TAB.BLOCKED;
  return (
    <SafeAreaView style={{flex: 1, backgroundColor: t.bg}}>
      <StatusBar barStyle={t.dark ? 'light-content' : 'dark-content'} backgroundColor={t.bg} />
      {ui ? (
        <Pressable onPress={() => Native.openInCall()} accessibilityLabel="Return to call" style={{backgroundColor: t.green, padding: 10, alignItems: 'center'}}>
          <Text style={{color: '#fff', fontWeight: '600'}}>
            {`Return to call · ${ui.name ?? (isBlankNumber(ui.number) ? 'Private number' : formatNumber(ui.number))}`}
          </Text>
        </Pressable>
      ) : null}
      <View style={{flexDirection: 'row', alignItems: 'center', paddingHorizontal: 16, paddingTop: 10, paddingBottom: 4}}>
        {sub ? (
          <Pressable accessibilityLabel="Back" onPress={() => setCurrent(current === TAB.BLOCKED ? TAB.SETTINGS : TAB.RECENTS)} style={{paddingRight: 12}}>
            <Text style={{color: t.text, fontSize: 22}}>←</Text>
          </Pressable>
        ) : null}
        <Text style={{color: t.text, fontSize: 26, fontWeight: '600', flex: 1}}>{TITLES[current]}</Text>
        {!sub ? (
          <Pressable accessibilityLabel="Settings" onPress={() => setCurrent(TAB.SETTINGS)} style={{padding: 6}}>
            <Text style={{color: t.text, fontSize: 22}}>⚙️</Text>
          </Pressable>
        ) : null}
      </View>
      <View style={{flex: 1}}>{screen()}</View>
      {!sub ? (
        <View pointerEvents="box-none" style={{position: 'absolute', left: 0, right: 0, bottom: 18, alignItems: 'center'}}>
          <View style={{flexDirection: 'row', backgroundColor: t.navy, borderRadius: 34, padding: 6, elevation: 8}}>
            {NAV.map(([id, icon, label]) => {
              const on = id === current;
              return (
                <Pressable
                  key={id}
                  accessibilityRole="tab"
                  accessibilityLabel={label}
                  accessibilityState={{selected: on}}
                  onPress={() => setCurrent(id)}
                  style={{flexDirection: 'row', alignItems: 'center', backgroundColor: on ? t.accent : 'transparent', borderRadius: 28, paddingHorizontal: on ? 16 : 14, paddingVertical: 10}}>
                  <Text style={{fontSize: 18, color: on ? t.onNavy : t.navyMuted}}>{icon}</Text>
                  {on ? <Text style={{marginLeft: 6, color: t.onNavy, fontWeight: '600'}}>{label}</Text> : null}
                </Pressable>
              );
            })}
          </View>
        </View>
      ) : null}
    </SafeAreaView>
  );
}

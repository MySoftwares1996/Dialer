import React, {useEffect, useRef, useState} from 'react';
import {Animated, BackHandler, Easing, Pressable, SafeAreaView, StatusBar, Text, View, useWindowDimensions} from 'react-native';
import {DataProvider} from './data';
import {DialProvider} from './dialing';
import {useCallState} from './calls';
import {CALL_STATE, Native, onNative} from './native';
import {P} from './permissions';
import {loadPrefs, setPref, usePrefs} from './prefs';
import {useTheme} from './theme';
import {Icon, IconName} from './components/Icon';
import {IconBtn} from './components/ui';
import {FavouritesScreen} from './screens/Favourites';
import {RecentsScreen} from './screens/Recents';
import {ContactsScreen} from './screens/Contacts';
import {KeypadScreen} from './screens/Keypad';
import {PAGE_TITLES, SettingsPage, SettingsScreen} from './screens/Settings';
import {Welcome} from './screens/Welcome';
import {formatNumber, isBlankNumber} from './logic/dial';

/** Must match MainActivity.TAB_* (notifications open a tab by number). */
export const TAB = {FAVOURITES: 0, RECENTS: 1, CONTACTS: 2, KEYPAD: 3, SETTINGS: 4, BLOCKED: 5};
const NAV: [number, IconName, string][] = [
  [TAB.FAVOURITES, 'star', 'Favourites'],
  [TAB.RECENTS, 'clock', 'Recents'],
  [TAB.CONTACTS, 'user', 'Contacts'],
  [TAB.KEYPAD, 'keypad', 'Keypad'],
];
const TITLES = ['Favourites', 'Recents', 'Contacts', 'Keypad'];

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

/** Settings (or one of its pages) requested by a notification / tel: link; null = stay on tabs. */
function settingsFor(tab?: number): SettingsPage | 'root' | null {
  if (tab === TAB.SETTINGS) return 'updates'; // only the update notification opens Settings
  if (tab === TAB.BLOCKED) return 'blocked';
  return null;
}

function Main({dial, tab}: LaunchProps) {
  const t = useTheme();
  const {get, loaded} = usePrefs();
  const {ui} = useCallState();
  const {width} = useWindowDimensions();
  const initialTab = dial ? TAB.KEYPAD : tab != null && tab >= 0 && tab <= TAB.KEYPAD ? tab : TAB.RECENTS;
  const [current, setCurrent] = useState(initialTab);
  const [visited, setVisited] = useState<Set<number>>(() => new Set([initialTab]));
  const initialSettings = settingsFor(tab);
  const [settings, setSettings] = useState<SettingsPage | 'root' | null>(initialSettings);
  const [dialReq, setDialReq] = useState(dial ? {number: dial, seq: 1} : undefined);
  const [skipWelcome, setSkipWelcome] = useState(false);

  // Smooth transitions, all on the native driver.
  const fade = useRef(new Animated.Value(1)).current;
  const slide = useRef(new Animated.Value(initialSettings ? 0 : 1)).current;

  const go = (id: number) => {
    if (id === current) return;
    setVisited(v => (v.has(id) ? v : new Set(v).add(id)));
    setCurrent(id);
    fade.setValue(0.4);
    Animated.timing(fade, {toValue: 1, duration: 160, easing: Easing.out(Easing.quad), useNativeDriver: true}).start();
  };
  const openSettings = (page: SettingsPage | 'root') => {
    const wasClosed = settings === null;
    setSettings(page);
    if (wasClosed) {
      slide.setValue(1);
      Animated.timing(slide, {toValue: 0, duration: 220, easing: Easing.out(Easing.cubic), useNativeDriver: true}).start();
    }
  };
  const closeSettings = () => {
    Animated.timing(slide, {toValue: 1, duration: 180, easing: Easing.in(Easing.cubic), useNativeDriver: true}).start(() => setSettings(null));
  };
  const back = () => {
    if (settings && settings !== 'root') setSettings('root');
    else if (settings) closeSettings();
  };

  useEffect(() => {
    loadPrefs();
    // People upgrading with everything already set up never see the welcome screen.
    (async () => {
      const ready = (await Native.isDefaultDialer().catch(() => false)) && (await Native.hasPermission(P.READ_CALL_LOG).catch(() => false));
      if (ready) {
        setPref('onboarded', true);
        setSkipWelcome(true);
      }
    })();
    const off = onNative<{dial: string | null; tab: number}>('newIntent', v => {
      if (!v) return;
      if (v.dial) {
        const n = v.dial;
        setSettings(null);
        setDialReq(r => ({number: n, seq: (r?.seq ?? 0) + 1}));
        go(TAB.KEYPAD);
      } else {
        const s = settingsFor(v.tab);
        if (s) openSettings(s);
        else if (v.tab >= 0) {
          setSettings(null);
          go(v.tab);
        }
      }
    });
    return off;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (settings) {
        back();
        return true;
      }
      if (current !== TAB.RECENTS) {
        go(TAB.RECENTS);
        return true;
      }
      return false;
    });
    return () => sub.remove();
  });

  if (!loaded) return <View style={{flex: 1, backgroundColor: t.bg}} />;
  if (!get('onboarded') && !skipWelcome) return <Welcome onDone={() => setSkipWelcome(true)} />;

  const screen = (id: number) => {
    switch (id) {
      case TAB.FAVOURITES:
        return <FavouritesScreen onOpenContacts={() => go(TAB.CONTACTS)} />;
      case TAB.CONTACTS:
        return <ContactsScreen />;
      case TAB.KEYPAD:
        return <KeypadScreen request={dialReq} />;
      default:
        return <RecentsScreen />;
    }
  };

  return (
    <SafeAreaView style={{flex: 1, backgroundColor: t.bg}}>
      <StatusBar barStyle={t.dark ? 'light-content' : 'dark-content'} backgroundColor={t.bg} />
      {ui ? (
        <Pressable
          onPress={() => Native.openInCall()}
          accessibilityRole="button"
          accessibilityLabel="Open call screen"
          style={{backgroundColor: ui.state === CALL_STATE.RINGING ? t.primary : t.green, paddingVertical: 10, flexDirection: 'row', justifyContent: 'center', alignItems: 'center'}}>
          <Icon name="phone" size={18} color="#fff" />
          <Text style={{color: '#fff', fontWeight: '600', marginLeft: 8}} numberOfLines={1}>
            {`${ui.state === CALL_STATE.RINGING ? 'Incoming call' : 'Return to call'} · ${ui.name ?? (isBlankNumber(ui.number) ? 'Private number' : formatNumber(ui.number))}`}
            {ui.state === CALL_STATE.RINGING ? '  ·  Tap to answer' : ''}
          </Text>
        </Pressable>
      ) : null}

      <View style={{flexDirection: 'row', alignItems: 'center', paddingLeft: 20, paddingRight: 8, paddingTop: 6}}>
        <Text style={{color: t.text, fontSize: 26, fontWeight: '600', flex: 1}}>{TITLES[current]}</Text>
        <IconBtn icon="settings" label="Settings" onPress={() => openSettings('root')} />
      </View>

      {/* Tabs stay mounted after their first visit: switching back is instant and keeps the scroll position. */}
      <Animated.View style={{flex: 1, opacity: fade}}>
        {NAV.map(([id]) =>
          visited.has(id) ? (
            <View key={id} style={{flex: 1, display: id === current ? 'flex' : 'none'}}>
              {screen(id)}
            </View>
          ) : null,
        )}
      </Animated.View>

      <View style={{flexDirection: 'row', backgroundColor: t.surface, borderTopWidth: 1, borderTopColor: t.line, paddingTop: 8, paddingBottom: 10}}>
        {NAV.map(([id, icon, label]) => {
          const on = id === current;
          return (
            <Pressable
              key={id}
              accessibilityRole="tab"
              accessibilityLabel={label}
              accessibilityState={{selected: on}}
              onPress={() => go(id)}
              style={{flex: 1, alignItems: 'center'}}>
              <View style={{backgroundColor: on ? t.primary + '30' : 'transparent', borderRadius: 16, paddingHorizontal: 20, paddingVertical: 4}}>
                <Icon name={on && icon === 'star' ? 'starFilled' : icon} size={24} color={on ? t.primary : t.sub} />
              </View>
              <Text style={{fontSize: 12, marginTop: 4, color: on ? t.text : t.sub, fontWeight: on ? '700' : '400'}}>{label}</Text>
            </Pressable>
          );
        })}
      </View>

      {settings ? (
        <Animated.View
          style={{
            position: 'absolute', top: 0, left: 0, right: 0, bottom: 0, backgroundColor: t.bg,
            transform: [{translateX: slide.interpolate({inputRange: [0, 1], outputRange: [0, width]})}],
          }}>
          <SafeAreaView style={{flex: 1}}>
            <View style={{flexDirection: 'row', alignItems: 'center', paddingHorizontal: 4, paddingTop: 6}}>
              <IconBtn icon="back" label="Back" onPress={back} />
              <Text style={{color: t.text, fontSize: 22, fontWeight: '600', marginLeft: 4}}>{settings === 'root' ? 'Settings' : PAGE_TITLES[settings]}</Text>
            </View>
            <SettingsScreen page={settings === 'root' ? null : settings} onPage={p => setSettings(p)} />
          </SafeAreaView>
        </Animated.View>
      ) : null}
    </SafeAreaView>
  );
}

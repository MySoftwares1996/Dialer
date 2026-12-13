import React, {createContext, useCallback, useContext, useEffect, useMemo, useRef, useState} from 'react';
import {AppState} from 'react-native';
import {Native, onNativeRaw, quiet} from './native';
import type {CallEntry} from './logic/recents';
import type {ContactEntry} from './logic/contacts';
import {ContactIndex} from './logic/contacts';

interface DataCtx {
  recents: CallEntry[];
  contacts: ContactEntry[];
  index: ContactIndex;
  reload: () => void;
}

const Ctx = createContext<DataCtx>({recents: [], contacts: [], index: new ContactIndex([]), reload: () => {}});
export const useData = () => useContext(Ctx);

/** Loads the call log + contacts, and reloads when the app resumes or either changes. */
export function DataProvider({children}: {children: React.ReactNode}) {
  const [recents, setRecents] = useState<CallEntry[]>([]);
  const [contacts, setContacts] = useState<ContactEntry[]>([]);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const load = useCallback(async () => {
    // Each list on its own: a failure in one (e.g. a missing permission) must not blank the other.
    const [r, c] = await Promise.allSettled([Native.recents(), Native.contacts()]);
    if (r.status === 'fulfilled') setRecents(r.value);
    if (c.status === 'fulfilled') setContacts(c.value);
  }, []);

  // Debounce bursts of change notifications; after a call ends give the system a moment to log it.
  const reload = useCallback(() => {
    if (timer.current) clearTimeout(timer.current);
    timer.current = setTimeout(load, 400);
  }, [load]);

  useEffect(() => {
    load();
    Native.watchData().catch(quiet);
    const off = onNativeRaw('dataChanged', reload);
    const sub = AppState.addEventListener('change', s => s === 'active' && reload());
    return () => {
      off();
      sub.remove();
      if (timer.current) clearTimeout(timer.current);
    };
  }, [load, reload]);

  const index = useMemo(() => new ContactIndex(contacts), [contacts]);
  const value = useMemo(() => ({recents, contacts, index, reload}), [recents, contacts, index, reload]);
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

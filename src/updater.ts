import {useCallback, useEffect, useState} from 'react';
import {AppState} from 'react-native';
import {Native, UpdateInfo, onNativeRaw, quiet} from './native';
import {setPref} from './prefs';

export type UpdateState =
  | {kind: 'idle'}
  | {kind: 'checking'}
  | {kind: 'uptodate'}
  | {kind: 'available'; info: UpdateInfo}
  | {kind: 'downloading'; info: UpdateInfo; progress: number}
  | {kind: 'needsPermission'; info: UpdateInfo}
  | {kind: 'error'; message: string; info?: UpdateInfo};

/** Check / download / install state machine for over-the-air updates (the work itself is native). */
export function useUpdater() {
  const [state, setState] = useState<UpdateState>({kind: 'idle'});

  useEffect(() => {
    const off = onNativeRaw('updateProgress', p => {
      const v = Number(p);
      if (!Number.isNaN(v)) setState(s => (s.kind === 'downloading' ? {...s, progress: v} : s));
    });
    return off;
  }, []);

  const check = useCallback(async () => {
    setState({kind: 'checking'});
    try {
      const info = await Native.checkForUpdate();
      setState(info ? {kind: 'available', info} : {kind: 'uptodate'});
    } catch (e) {
      setState({kind: 'error', message: errText(e)});
    }
  }, []);

  const install = useCallback(async (info: UpdateInfo) => {
    if (!(await Native.canRequestInstalls())) {
      setState({kind: 'needsPermission', info});
      return;
    }
    setState({kind: 'downloading', info, progress: 0});
    try {
      await Native.downloadAndInstall(info);
      // The system installer takes over from here; if we are still alive, offer the update again.
      setState({kind: 'available', info});
    } catch (e) {
      setState({kind: 'error', message: errText(e), info});
    }
  }, []);

  const allowInstalls = useCallback(() => {
    Native.openInstallSettings().catch(quiet);
  }, []);

  // Coming back from the "install unknown apps" screen: continue where we left off.
  useEffect(() => {
    const sub = AppState.addEventListener('change', async s => {
      if (s !== 'active') return;
      if (state.kind === 'needsPermission' && (await Native.canRequestInstalls())) install(state.info);
    });
    return () => sub.remove();
  }, [state, install]);

  const skip = useCallback((info: UpdateInfo) => {
    setPref('skipped_version', info.version);
    setState({kind: 'idle'});
  }, []);

  return {state, check, install, allowInstalls, skip};
}

function errText(e: unknown) {
  const m = e instanceof Error ? e.message : String(e);
  return m.replace(/^Error:\s*/, '') || 'Update failed';
}

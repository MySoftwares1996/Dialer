import {useSyncExternalStore} from 'react';
import {Native} from './native';

/** Settings live in the same SharedPreferences file the native side reads (same keys, same defaults). */
export const PREF_DEFAULTS = {
  auto_update: true,
  update_mobile: false,
  ask_record: false,
  consent: false,
  dial_tones: true,
  dial_vibrate: true,
  theme_mode: 0, // 0 system, 1 dark, 2 light
  flash_ring: false,
  flip_silence: false,
  keep_screen: false,
  block_spam: true,
  prefer_earpiece: false,
  community_spam: true,
  silence_unknown: false,
  big_buttons: false,
  speak_caller: false,
  retention_days: 0,
  onboarded: false,
  default_sim: null as string | null,
  skipped_version: null as string | null,
  update_error: null as string | null,
};
export type PrefKey = keyof typeof PREF_DEFAULTS;

type Raw = Record<string, unknown>;
let raw: Raw = {};
let snapshot: Raw = {};
let loaded = false;
const listeners = new Set<() => void>();

function emit() {
  snapshot = {...raw};
  listeners.forEach(l => l());
}

export async function loadPrefs(): Promise<void> {
  try {
    raw = await Native.prefs();
  } catch {
    raw = {};
  }
  loaded = true;
  emit();
}

export function getPref<K extends PrefKey>(key: K): (typeof PREF_DEFAULTS)[K];
export function getPref(key: string): unknown;
export function getPref(key: string): unknown {
  const v = raw[key];
  if (v === undefined || v === null) return (PREF_DEFAULTS as Record<string, unknown>)[key] ?? null;
  return v;
}

export function setPref(key: string, value: boolean | number | string | null): void {
  if (value === null) {
    delete raw[key];
    Native.setString(key, null).catch(() => {});
  } else {
    raw[key] = value;
    if (typeof value === 'boolean') Native.setBool(key, value).catch(() => {});
    else if (typeof value === 'number') Native.setInt(key, value).catch(() => {});
    else Native.setString(key, value).catch(() => {});
  }
  emit();
}

/** Re-render when any preference changes; returns a stable reader. */
export function usePrefs() {
  useSyncExternalStore(
    cb => {
      listeners.add(cb);
      return () => listeners.delete(cb);
    },
    () => snapshot,
  );
  return {loaded, get: getPref, set: setPref};
}

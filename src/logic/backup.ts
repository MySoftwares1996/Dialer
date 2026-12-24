/** Settings backup: the app's saved settings and call notes as one piece of text you can keep anywhere. */
const MARK = 'dialer-backup';
// Things that describe this install rather than the person's choices.
const SKIP = new Set(['skipped_version', 'update_error', 'onboarded', 'consent', 'asked_mic']);

export function buildBackup(prefs: Record<string, unknown>): string {
  const out: Record<string, boolean | number | string> = {};
  for (const [k, v] of Object.entries(prefs)) {
    if (SKIP.has(k)) continue;
    if (typeof v === 'boolean' || typeof v === 'string' || (typeof v === 'number' && Number.isInteger(v))) out[k] = v;
  }
  return JSON.stringify({app: MARK, version: 1, prefs: out});
}

/** The settings found in a backup, or null when the text is not one of ours. */
export function parseBackup(text: string): Record<string, boolean | number | string> | null {
  try {
    const o = JSON.parse(text.trim());
    if (!o || o.app !== MARK || typeof o.prefs !== 'object' || o.prefs === null) return null;
    const out: Record<string, boolean | number | string> = {};
    for (const [k, v] of Object.entries(o.prefs as Record<string, unknown>)) {
      if (k.length > 120 || SKIP.has(k)) continue;
      if (typeof v === 'boolean' || typeof v === 'string' || (typeof v === 'number' && Number.isInteger(v))) out[k] = v;
    }
    return out;
  } catch {
    return null;
  }
}

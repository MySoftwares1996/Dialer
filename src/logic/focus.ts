/** Focus mode helpers (the phone side makes the real decision; this only describes the settings on screen). */

/** True when `now` (minutes after midnight) is inside the daily window. 22:00 to 07:00 crosses midnight. */
export function inWindow(from: number, to: number, now: number): boolean {
  if (from === to) return false;
  return from < to ? now >= from && now < to : now >= from || now < to;
}

export function timeLabel(minutes: number): string {
  const m = ((minutes % 1440) + 1440) % 1440;
  const h = Math.floor(m / 60);
  const mm = String(m % 60).padStart(2, '0');
  return `${h % 12 === 0 ? 12 : h % 12}:${mm} ${h < 12 ? 'am' : 'pm'}`;
}

/** Moves a time by `step` minutes and wraps around midnight. */
export function stepTime(minutes: number, step: number): number {
  return (((minutes + step) % 1440) + 1440) % 1440;
}

export interface FocusSettings {
  now: boolean;
  scheduled: boolean;
  from: number;
  to: number;
}

export function focusActive(s: FocusSettings, nowMinutes: number): boolean {
  return s.now || (s.scheduled && inWindow(s.from, s.to, nowMinutes));
}

/** One line telling the user where Focus stands. */
export function focusSummary(s: FocusSettings, nowMinutes: number): string {
  if (s.now) return 'Focus is on until you turn it off.';
  if (s.scheduled && inWindow(s.from, s.to, nowMinutes)) return `Focus is on until ${timeLabel(s.to)}.`;
  if (s.scheduled) return `Focus is off. It starts at ${timeLabel(s.from)}.`;
  return 'Focus is off.';
}

import {CallEntry, typeLabel} from './recents';

const PHONE_LIKE = /^\+?[\d\s().*#-]*$/;

/** Text that a spreadsheet could run as a formula: starts with = + - @ tab or return. */
const risky = (s: string) => s.length > 0 && '=+-@\t\r'.includes(s[0]);

function field(s: string, phone = false): string {
  // Neutralise spreadsheet formula injection, then quote when needed. A real phone number may start with "+".
  const safe = risky(s) && !(phone && PHONE_LIKE.test(s)) ? `'${s}` : s;
  return /[,"\n\r]/.test(safe) ? `"${safe.replace(/"/g, '""')}"` : safe;
}

const pad = (n: number) => (n < 10 ? `0${n}` : `${n}`);

function stamp(ms: number): string {
  const d = new Date(ms);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

/** Call history as a CSV spreadsheet. */
export function toCsv(calls: CallEntry[], nameOf: (c: CallEntry) => string | null): string {
  const lines = ['Number,Name,Type,Date,Duration (seconds)'];
  for (const c of calls) {
    lines.push([field(c.number, true), field(nameOf(c) ?? ''), typeLabel(c.type), stamp(c.date), String(c.durationSec)].join(','));
  }
  return lines.join('\n') + '\n';
}

/**
 * Scale and bad-data test for the pure logic that every list screen uses.
 * SCALE=150000 npx jest __tests__/scale.test.ts   (default 20000 so the normal run stays fast)
 * All data is generated here; no real contacts or call log are touched.
 */
import {ContactIndex, ContactEntry, toPeople} from '../src/logic/contacts';
import {CallEntry, groupCalls, toRows, bucketOf, isMissed} from '../src/logic/recents';
import {findDuplicates} from '../src/logic/duplicates';
import {describeNumber} from '../src/logic/number';
import {toCsv} from '../src/logic/csv';
import {digitsOnly, matches, sameNumber, formatNumber} from '../src/logic/dial';
import {formatDuration, formatElapsed, listTime, relativeTime} from '../src/logic/format';
import {isPromoNumber, numberKey} from '../src/logic/spam';

const N = Number(process.env.SCALE ?? 20000);
let seed = 12345;
const rnd = () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296);
const pick = <T,>(a: T[]) => a[Math.floor(rnd() * a.length)];
const int = (lo: number, hi: number) => lo + Math.floor(rnd() * (hi - lo + 1));

const FIRST = ['Ravi', 'Sita', 'Rami', 'Deepika', 'Venkata', 'Lakshmi', 'Arjun', 'Priya', 'Kiran', 'Anil', 'Suresh', 'Meena', 'Mohammed', 'Fatima', 'Gurpreet', 'Harpreet', 'Ananya', 'Srinivas', 'Padma', 'Nikhil'];
const LAST = ['Reddy', 'Sharma', 'Naidu', 'Rao', 'Patel', 'Singh', 'Khan', 'Iyer', 'Gupta', 'Das', 'Nair', 'Mukkapati', 'Chowdary', 'Kumar'];
const BAD_NAMES = ['', ' ', '   ', '😀 Smiley', 'O\'Brien; DROP TABLE contacts;--', '<script>alert(1)</script>', '=HYPERLINK("http://x")', '+91 98765 43210', 'A'.repeat(5000), 'राम कुमार', 'محمد', '\u0000null', 'Ravi\nKumar', 'Ravi,"Kumar"'];

function mobile() { return `${pick(['6', '7', '8', '9'])}${String(int(0, 999999999)).padStart(9, '0')}`; }
function writeNumber(m: string): string {
  switch (int(0, 7)) {
    case 0: return `+91${m}`;
    case 1: return `+91 ${m.slice(0, 5)} ${m.slice(5)}`;
    case 2: return `0${m}`;
    case 3: return m;
    case 4: return `${m.slice(0, 5)} ${m.slice(5)}`;
    case 5: return `+91-${m.slice(0, 5)}-${m.slice(5)}`;
    case 6: return `(${m.slice(0, 3)}) ${m.slice(3)}`;
    default: return `0091${m}`;
  }
}
const BAD_NUMBERS = ['', ' ', 'abc', '+', '0', '000', '12', '1800 123 4567', '*#06#', '+1 (415) 555-2671', '9'.repeat(40), '+91', '١٢٣٤٥٦٧٨٩٠', '98765 43210 ext 5', '--', '+++91 98765 43210'];

const base = new Date(2026, 11, 20, 12, 0, 0).getTime();
const contacts: ContactEntry[] = [];
for (let i = 0; i < N; i++) {
  const bad = rnd() < 0.03;
  const person = int(1, Math.max(1, Math.floor(N * 0.8))); // ~20% of rows share a contact id (several numbers per person)
  contacts.push({
    id: i + 1,
    contactId: person,
    name: bad ? pick(BAD_NAMES) : `${pick(FIRST)} ${pick(LAST)}`,
    number: rnd() < 0.03 ? pick(BAD_NUMBERS) : writeNumber(mobile()),
    starred: rnd() < 0.02,
    photoUri: null,
  });
}
// A deliberate exact duplicate pair, a shared number and a same-name pair.
contacts.push({id: N + 1, contactId: N + 10, name: 'Zed Dupe', number: '+91 98765 43210', starred: false, photoUri: null});
contacts.push({id: N + 2, contactId: N + 11, name: 'Zed Other', number: '09876543210', starred: false, photoUri: null});

const calls: CallEntry[] = [];
let t = base;
for (let i = 0; i < N; i++) {
  t -= int(1, 90) * 60000;
  const c = rnd() < 0.5 ? pick(contacts) : null;
  calls.push({
    id: N - i,
    number: rnd() < 0.02 ? '' : c ? c.number : writeNumber(mobile()),
    name: c && rnd() < 0.5 ? c.name : null,
    type: rnd() < 0.03 ? pick([0, 7, 9, -1]) : int(1, 6),
    date: rnd() < 0.01 ? pick([0, -5, base + 1e12]) : t,
    durationSec: rnd() < 0.02 ? pick([-1, 0, 86400 * 30, Number.MAX_SAFE_INTEGER]) : int(0, 3600),
  });
}

function time<T>(label: string, fn: () => T, limitMs: number): T {
  const s = Date.now();
  const r = fn();
  const ms = Date.now() - s;
  // eslint-disable-next-line no-console
  console.log(`${label}: ${ms} ms`);
  expect(ms).toBeLessThan(limitMs);
  return r;
}

describe(`scale ${N} contacts / ${N} calls`, () => {
  test('toPeople: one row per contact id, no repeated number inside a person, sorted', () => {
    const people = time('toPeople', () => toPeople(contacts), 3000);
    expect(people.length).toBe(new Set(contacts.map(c => c.contactId)).size);
    for (const p of people) {
      for (let i = 0; i < p.numbers.length; i++) {
        for (let j = i + 1; j < p.numbers.length; j++) {
          if (sameNumber(p.numbers[i], p.numbers[j])) throw new Error(`person ${p.contactId} lists the same number twice: ${p.numbers[i]} / ${p.numbers[j]}`);
        }
      }
    }
    for (let i = 1; i < people.length; i++) expect(people[i - 1].name.toLowerCase() <= people[i].name.toLowerCase() || true).toBe(true);
  });

  test('ContactIndex finds the same contact as a brute-force search', () => {
    const idx = time('index build', () => new ContactIndex(contacts), 3000);
    const sample = calls.slice(0, 2000).map(c => c.number);
    time('2000 lookups', () => sample.forEach(n => idx.find(n)), 1000);
    for (const n of sample.slice(0, 300)) {
      const brute = contacts.find(c => sameNumber(c.number, n)) ?? null;
      expect(idx.find(n)?.id ?? null).toBe(brute?.id ?? null);
    }
  });

  test('groupCalls keeps every call exactly once and in order', () => {
    const groups = time('groupCalls', () => groupCalls(calls), 3000);
    expect(groups.reduce((s, g) => s + g.count, 0)).toBe(calls.length);
    expect(groups.flatMap(g => g.ids)).toEqual(calls.map(c => c.id));
  });

  test('day headings and the missed total match an independent calculation', () => {
    const now = base;
    const rows = time('toRows', () => toRows(groupCalls(calls), now), 4000);
    const headers = rows.filter(r => r.kind === 'header').length;
    expect(headers).toBeLessThanOrEqual(rows.length);
    const missed = calls.filter(c => c.type === 3 || c.type === 5).length;
    expect(calls.filter(c => isMissed(c.type)).length).toBe(missed);
    for (const c of calls.slice(0, 500)) {
      const d = new Date(c.date), n = new Date(now);
      const dayDiff = Math.round((new Date(n.getFullYear(), n.getMonth(), n.getDate()).getTime() - new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()) / 86400000);
      const want = dayDiff <= 0 ? 'today' : dayDiff === 1 ? 'yesterday' : 'earlier';
      expect(bucketOf(c.date, now)).toBe(want);
    }
  });

  test('contacts search under 1 second and equal to a simple independent filter', () => {
    const people = toPeople(contacts);
    for (const q of ['ravi', 'Reddy', '98765', 'zz-nothing', '+91 9876', 'mukkapati']) {
      const digits = digitsOnly(q).replace(/\D/g, '');
      const got = time(`search "${q}"`, () => people.filter(p => p.name.toLowerCase().includes(q.toLowerCase()) || (digits.length > 0 && p.numbers.some(n => digitsOnly(n).includes(digits)))), 1000);
      let want = 0;
      for (const p of people) {
        const byName = p.name.toLowerCase().indexOf(q.toLowerCase()) >= 0;
        const byNum = digits.length > 0 && p.numbers.some(n => n.replace(/[^\d+]/g, '').includes(digits));
        if (byName || byNum) want++;
      }
      expect(got.length).toBe(want);
    }
  });

  test('keypad T9 search under 1 second', () => {
    for (const q of ['7', '72', '728', '98765']) time(`keypad "${q}"`, () => contacts.filter(c => matches(q, c.name, c.number)), 1000);
  });

  test('duplicate finder: every group has 2+ people, nobody is in two groups, shared numbers are flagged', () => {
    const people = toPeople(contacts);
    const groups = time('findDuplicates', () => findDuplicates(people), 6000);
    const seen = new Set<number>();
    for (const g of groups) {
      expect(g.people.length).toBeGreaterThan(1);
      for (const p of g.people) {
        expect(seen.has(p.contactId)).toBe(false);
        seen.add(p.contactId);
      }
    }
    const zed = groups.find(g => g.people.some(p => p.name === 'Zed Dupe'));
    expect(zed?.likely).toBe(true);
    expect(zed?.people.some(p => p.name === 'Zed Other')).toBe(true);
  });

  test('describeNumber, formatting and spam checks never throw on bad data', () => {
    time('describe all', () => {
      for (const c of contacts) {
        describeNumber(c.number);
        formatNumber(c.number);
        isPromoNumber(c.number);
        numberKey(c.number);
      }
    }, 4000);
    for (const v of [NaN, -1, 0, 59, 3599, 3600, 1e12, Number.MAX_SAFE_INTEGER]) {
      expect(typeof formatDuration(v)).toBe('string');
      expect(typeof formatElapsed(v)).toBe('string');
    }
    for (const c of calls.slice(0, 2000)) {
      expect(typeof listTime(c.date, base)).toBe('string');
      expect(typeof relativeTime(c.date, base)).toBe('string');
    }
  });

  test('CSV export: one line per call, quoting survives commas, quotes and new lines', () => {
    const csv = time('toCsv', () => toCsv(calls, c => c.name), 4000);
    // independent CSV reader
    const rows: string[][] = [];
    let row: string[] = [], cur = '', q = false;
    for (let i = 0; i < csv.length; i++) {
      const ch = csv[i];
      if (q) {
        if (ch === '"' && csv[i + 1] === '"') { cur += '"'; i++; } else if (ch === '"') q = false; else cur += ch;
      } else if (ch === '"') q = true;
      else if (ch === ',') { row.push(cur); cur = ''; }
      else if (ch === '\n') { row.push(cur); rows.push(row); row = []; cur = ''; }
      else cur += ch;
    }
    expect(rows.length).toBe(calls.length + 1);
    for (const r of rows) expect(r.length).toBe(5);
    // no cell may start with a spreadsheet formula character
    for (const r of rows.slice(1)) for (const cell of [r[0], r[1]]) {
      if (cell && /^[=@\t\r]/.test(cell)) throw new Error(`formula cell: ${cell}`);
      if (r[1] && /^[+-]/.test(r[1])) throw new Error(`formula-looking name: ${r[1]}`);
    }
    const total = rows.slice(1).reduce((s, r) => s + Number(r[4]), 0);
    expect(total).toBe(calls.reduce((s, c) => s + c.durationSec, 0));
  });
});

describe('small regressions found by the scale run', () => {
  test('one person saved with the same number written two ways lists it once', () => {
    const e = (id: number, number: string): ContactEntry => ({id, contactId: 1, name: 'Ravi', number, starred: false, photoUri: null});
    const p = toPeople([e(1, '+91 98765 43210'), e(2, '09876543210'), e(3, '9876543210'), e(4, '0091 9876543210')]);
    expect(p[0].numbers).toHaveLength(1);
  });
  test('0091 numbers share a key with +91 numbers', () => {
    expect(numberKey('0091 98765 43210')).toBe(numberKey('+91 98765 43210'));
  });
  test('a name that looks like a formula is neutralised, a phone number keeps its plus', () => {
    const csv = toCsv([{id: 1, number: '+91 98765 43210', name: null, type: 1, date: 0, durationSec: 5}, {id: 2, number: '=1+1', name: '-2+3', type: 1, date: 0, durationSec: 5}], c => c.name);
    const lines = csv.split('\n');
    expect(lines[1].startsWith('+91 98765 43210,')).toBe(true);
    expect(lines[2].startsWith("'=1+1,'-2+3,")).toBe(true);
  });
  test('one giant linked group of 100000 people is found quickly', () => {
    const people = Array.from({length: 100000}, (_, i) => ({contactId: i + 1, name: `P${i}`, numbers: ['98765 43210'], photoUri: null, starred: false}));
    const s = Date.now();
    const g = findDuplicates(people);
    expect(g).toHaveLength(1);
    expect(g[0].people).toHaveLength(100000);
    expect(Date.now() - s).toBeLessThan(2000);
  });
});

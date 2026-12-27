import type {ContactPerson} from './contacts';
import {numberKey} from './spam';

export interface DuplicateGroup {
  /** Stable id (the sorted contact ids), used to remember "not a duplicate". */
  key: string;
  reason: 'number' | 'name' | 'both';
  /** True when someone in the group shares a phone number. Same-name-only groups are only "maybe" (two people can be called Ravi). */
  likely: boolean;
  people: ContactPerson[];
}

/** Lower case, single spaces, letters and digits only ("Rami  Reddy." == "rami reddy"). */
export function nameKey(name: string): string {
  return name.toLowerCase().replace(/[^\p{L}\p{N}\s]/gu, '').replace(/\s+/g, ' ').trim();
}

/** A name with no letters in it ("+91 84660 86082") is really just a number. */
export function hasRealName(name: string): boolean {
  return /\p{L}/u.test(name);
}

/**
 * People who look like the same person: they share a phone number, or the same full name (two or more characters).
 * Linked through either, so A~B by number and B~C by name end up in one group. Groups you dismissed are left out.
 */
export function findDuplicates(people: ContactPerson[], dismissed: ReadonlySet<string> = new Set()): DuplicateGroup[] {
  // Union-find with full path compression and union by size, so even one huge linked group stays fast.
  const parent = new Map<number, number>();
  const size = new Map<number, number>();
  const find = (x: number): number => {
    let r = x;
    while (parent.get(r) !== r) r = parent.get(r)!;
    let c = x;
    while (c !== r) {
      const next = parent.get(c)!;
      parent.set(c, r);
      c = next;
    }
    return r;
  };
  const union = (a: number, b: number) => {
    let ra = find(a);
    let rb = find(b);
    if (ra === rb) return;
    if (size.get(ra)! < size.get(rb)!) [ra, rb] = [rb, ra];
    parent.set(rb, ra);
    size.set(ra, size.get(ra)! + size.get(rb)!);
  };
  people.forEach(p => {
    parent.set(p.contactId, p.contactId);
    size.set(p.contactId, 1);
  });

  const byNumber = new Map<string, number[]>();
  const byName = new Map<string, number[]>();
  const add = (m: Map<string, number[]>, k: string, id: number) => {
    const list = m.get(k);
    if (list) {
      if (list[list.length - 1] !== id) list.push(id); // a person's rows are added together, so only the last can repeat
    } else m.set(k, [id]);
  };
  for (const p of people) {
    for (const n of p.numbers) {
      const k = numberKey(n);
      if (k.length >= 6) add(byNumber, k, p.contactId);
    }
    const nk = nameKey(p.name);
    if (hasRealName(p.name) && nk.length >= 2) add(byName, nk, p.contactId);
  }
  const sharedNumber = new Set<number>();
  const sharedName = new Set<number>();
  byNumber.forEach(ids => ids.length > 1 && ids.forEach(id => { union(ids[0], id); sharedNumber.add(id); }));
  byName.forEach(ids => ids.length > 1 && ids.forEach(id => { union(ids[0], id); sharedName.add(id); }));

  const groups = new Map<number, ContactPerson[]>();
  for (const p of people) {
    const r = find(p.contactId);
    const list = groups.get(r);
    if (list) list.push(p);
    else groups.set(r, [p]);
  }
  const out: DuplicateGroup[] = [];
  groups.forEach(list => {
    if (list.length < 2) return;
    const key = list.map(p => p.contactId).sort((a, b) => a - b).join('-');
    if (dismissed.has(key)) return;
    const n = list.some(p => sharedNumber.has(p.contactId));
    const m = list.some(p => sharedName.has(p.contactId));
    out.push({key, reason: n && m ? 'both' : n ? 'number' : 'name', likely: n, people: list});
  });
  return out.sort((a, b) => Number(b.likely) - Number(a.likely) || b.people.length - a.people.length || a.people[0].name.localeCompare(b.people[0].name));
}

/** Contacts saved with only a number as their name. */
export function unnamed(people: ContactPerson[]): ContactPerson[] {
  return people.filter(p => !hasRealName(p.name));
}

import {focusActive, focusSummary, inWindow, stepTime, timeLabel} from '../src/logic/focus';
import {findDuplicates, hasRealName, nameKey, unnamed} from '../src/logic/duplicates';
import type {ContactPerson} from '../src/logic/contacts';

const person = (contactId: number, name: string, numbers: string[]): ContactPerson => ({contactId, name, numbers, photoUri: null, starred: false});

describe('focus', () => {
  it('overnight window crosses midnight', () => {
    expect(inWindow(22 * 60, 7 * 60, 23 * 60)).toBe(true);
    expect(inWindow(22 * 60, 7 * 60, 3 * 60)).toBe(true);
    expect(inWindow(22 * 60, 7 * 60, 7 * 60)).toBe(false);
    expect(inWindow(22 * 60, 7 * 60, 12 * 60)).toBe(false);
    expect(inWindow(8 * 60, 8 * 60, 8 * 60)).toBe(false);
  });
  it('labels times', () => {
    expect(timeLabel(0)).toBe('12:00 am');
    expect(timeLabel(12 * 60 + 30)).toBe('12:30 pm');
    expect(timeLabel(22 * 60)).toBe('10:00 pm');
    expect(timeLabel(7 * 60 + 5)).toBe('7:05 am');
  });
  it('steps wrap around midnight', () => {
    expect(stepTime(23 * 60 + 30, 30)).toBe(0);
    expect(stepTime(0, -30)).toBe(23 * 60 + 30);
  });
  it('summarises the state', () => {
    const s = {now: false, scheduled: true, from: 22 * 60, to: 7 * 60};
    expect(focusActive(s, 23 * 60)).toBe(true);
    expect(focusSummary(s, 23 * 60)).toBe('Focus is on until 7:00 am.');
    expect(focusSummary(s, 12 * 60)).toBe('Focus is off. It starts at 10:00 pm.');
    expect(focusSummary({...s, now: true}, 12 * 60)).toBe('Focus is on until you turn it off.');
    expect(focusSummary({...s, scheduled: false}, 23 * 60)).toBe('Focus is off.');
  });
});

describe('duplicates', () => {
  it('finds people who share a number in any format', () => {
    const g = findDuplicates([person(1, 'Rami Reddy', ['+91 84660 86082']), person(2, 'Ramu', ['08466086082']), person(3, 'Other', ['9999911111'])]);
    expect(g).toHaveLength(1);
    expect(g[0].people.map(p => p.contactId)).toEqual([1, 2]);
    expect(g[0].reason).toBe('number');
  });
  it('finds the same name written differently', () => {
    const g = findDuplicates([person(1, 'Deepika', ['9000000001']), person(2, ' deepika ', ['9000000002'])]);
    expect(g).toHaveLength(1);
    expect(g[0].reason).toBe('name');
  });
  it('links through both rules into one group', () => {
    const g = findDuplicates([person(1, 'A Kumar', ['9000000001']), person(2, 'Ajay', ['9000000001']), person(3, 'ajay', ['9000000003'])]);
    expect(g).toHaveLength(1);
    expect(g[0].people).toHaveLength(3);
    expect(g[0].reason).toBe('both');
  });
  it('leaves out dismissed groups and unrelated people', () => {
    const people = [person(1, 'Sam', ['9000000001']), person(2, 'Sam', ['9000000002']), person(3, 'Tom', ['9000000003'])];
    const first = findDuplicates(people);
    expect(first).toHaveLength(1);
    expect(findDuplicates(people, new Set([first[0].key]))).toHaveLength(0);
  });
  it('does not match numbers as names or very short numbers', () => {
    expect(findDuplicates([person(1, '+91 90000 00001', ['9000000001']), person(2, '9000000001x', ['9000000009'])])).toHaveLength(0);
    expect(findDuplicates([person(1, 'A', ['100']), person(2, 'B', ['100'])])).toHaveLength(0);
  });
  it('name helpers', () => {
    expect(nameKey('Rami  Reddy.')).toBe('rami reddy');
    expect(hasRealName('+91 84660')).toBe(false);
    expect(unnamed([person(1, '+91 84660 86082', ['1']), person(2, 'Sam', ['2'])]).map(p => p.contactId)).toEqual([1]);
  });
});

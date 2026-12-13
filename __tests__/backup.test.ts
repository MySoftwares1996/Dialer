import {buildBackup, parseBackup} from '../src/logic/backup';

test('round trip keeps settings and notes, drops install details', () => {
  const text = buildBackup({block_spam: false, retention_days: 30, 'note:123:9': 'hi', onboarded: true, skipped_version: '1.0', bad: 1.5, nul: null});
  expect(parseBackup(text)).toEqual({block_spam: false, retention_days: 30, 'note:123:9': 'hi'});
});

test('rejects text that is not a backup', () => {
  expect(parseBackup('hello')).toBeNull();
  expect(parseBackup('{"a":1}')).toBeNull();
  expect(parseBackup('{"app":"dialer-backup","prefs":null}')).toBeNull();
});

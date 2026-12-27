import {DEFAULT_REPLIES, MAX_REPLIES, parseReplies, serializeReplies} from '../src/logic/replies';

test('nothing set means the defaults', () => {
  expect(parseReplies('')).toEqual(DEFAULT_REPLIES);
  expect(parseReplies(null)).toEqual(DEFAULT_REPLIES);
  expect(parseReplies(' \n \n')).toEqual(DEFAULT_REPLIES);
});
test('lines are trimmed, blanks dropped, count and length capped', () => {
  expect(parseReplies('  Hi  \n\nBye')).toEqual(['Hi', 'Bye']);
  expect(parseReplies(Array.from({length: 20}, (_, i) => `r${i}`).join('\n'))).toHaveLength(MAX_REPLIES);
  expect(parseReplies('x'.repeat(500))[0]).toHaveLength(160);
});
test('saving the defaults stores nothing; edits round-trip', () => {
  expect(serializeReplies(DEFAULT_REPLIES)).toBe('');
  const s = serializeReplies(['On a call', '', 'Text me']);
  expect(parseReplies(s)).toEqual(['On a call', 'Text me']);
});

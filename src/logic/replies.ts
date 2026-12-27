/** Quick replies for a declined call. One per line in the setting; same rules as CallExtrasLogic.parseReplies. */
export const DEFAULT_REPLIES = ["Can't talk now. I'll call you back.", "I'm on my way.", "I'm in a meeting.", 'Call me later?'];
export const MAX_REPLIES = 6;
export const MAX_REPLY_LENGTH = 160;

export function parseReplies(raw: string | null | undefined): string[] {
  const list = (raw ?? '')
    .split('\n')
    .map(s => s.trim().slice(0, MAX_REPLY_LENGTH))
    .filter(Boolean)
    .slice(0, MAX_REPLIES);
  return list.length > 0 ? list : DEFAULT_REPLIES;
}

/** The text to store for an edited list (empty when it matches the defaults, so future default changes still apply). */
export function serializeReplies(list: string[]): string {
  const clean = list.map(s => s.trim().slice(0, MAX_REPLY_LENGTH)).filter(Boolean).slice(0, MAX_REPLIES);
  return clean.join('\n') === DEFAULT_REPLIES.join('\n') ? '' : clean.join('\n');
}

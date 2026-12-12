/** Turns GitHub's auto-generated release body (markdown) into short plain "What's new" text. */
export function cleanReleaseNotes(body: string): string {
  const out: string[] = [];
  for (const raw of body.split(/\r?\n/)) {
    let l = raw.trim();
    if (l === '') {
      if (out.length > 0 && out[out.length - 1] !== '') out.push('');
      continue;
    }
    if (/^(\*\*)?full changelog/i.test(l)) continue;
    l = l.replace(/^#{1,6}\s*/, '');
    l = l.replace(/^[-*+]\s+/, '• ');
    l = l.replace(/\*\*/g, '').replace(/__/g, '').replace(/`/g, '');
    l = l.replace(/\[([^\]]+)]\([^)]*\)/g, '$1');
    l = l.replace(/\s+by\s+@[\w[\]-]+(\s+in\s+https?:\/\/\S+)?/g, '');
    l = l.replace(/\s+in\s+https?:\/\/\S+/g, '');
    l = l.replace(/https?:\/\/\S+/g, '').trim();
    if (l === '' || l === '•') continue;
    out.push(l);
  }
  while (out.length > 0 && out[out.length - 1] === '') out.pop();
  return out.join('\n');
}

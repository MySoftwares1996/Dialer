/**
 * Spots promotional calls from the number alone (works offline, sends nothing anywhere). India's regulator
 * makes every telemarketer call from a 140-series number; 1600-series numbers are banks and services sending
 * real alerts, so they are not touched. Mirrors SpamFilter.kt, which does the actual rejecting.
 */
export function isPromoNumber(number: string | null | undefined): boolean {
  const d = (number ?? '').replace(/\D/g, '');
  let n: string;
  if (d.length === 12 && d.startsWith('91')) n = d.slice(2);
  else if (d.length === 14 && d.startsWith('0091')) n = d.slice(4);
  else if (d.length === 11 && d.startsWith('0')) n = d.slice(1);
  else if (d.length === 10) n = d;
  else return false;
  return n.startsWith('140');
}

/** Key that makes every way of writing a number compare equal (no +91, no leading 0, no spaces). */
export function numberKey(number: string): string {
  const d = number.replace(/\D/g, '');
  if (d.length === 12 && d.startsWith('91')) return d.slice(2);
  if (d.length === 11 && d.startsWith('0')) return d.slice(1);
  return d;
}

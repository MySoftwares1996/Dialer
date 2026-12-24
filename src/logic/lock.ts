/** How long the app can sit in the background before it asks to be unlocked again. */
export const RELOCK_AFTER_MS = 30_000;

/** True when the app was away long enough that it should lock again. */
export function shouldRelock(enabled: boolean, leftAt: number | null, now: number, graceMs: number = RELOCK_AFTER_MS): boolean {
  return enabled && leftAt != null && now - leftAt >= graceMs;
}

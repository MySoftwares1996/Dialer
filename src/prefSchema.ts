/** Settings live in the same SharedPreferences file the native side reads (same keys, same defaults). */
export const PREF_DEFAULTS = {
  auto_update: true,
  update_mobile: false,
  ask_record: false,
  consent: false,
  dial_tones: true,
  dial_vibrate: true,
  theme_mode: 0, // 0 system, 1 dark, 2 light
  flash_ring: false,
  flip_silence: false,
  keep_screen: false,
  block_spam: true,
  prefer_earpiece: false,
  community_spam: true,
  silence_unknown: false,
  big_buttons: false,
  call_style: 0, // incoming call screen: 0 slide to answer, 1 Accept / Decline buttons
  speak_caller: false, // old on/off switch, now announce_mode (kept so old settings carry over)
  announce_mode: 0, // say who is calling: 0 off, 1 with headphones or Bluetooth, 2 always
  auto_answer: 0, // seconds before a call is answered by itself (0 off); only with headphones or Bluetooth
  call_pill: true, // floating call pill over other apps
  incoming_popup: true, // compact incoming-call pop-up over other apps
  quick_replies: '', // one reply per line; empty = the built-in ones
  focus_now: false,
  focus_sched: false,
  focus_from: 22 * 60, // minutes after midnight
  focus_to: 7 * 60,
  focus_allow: 0, // who rings in Focus: 0 favourites only, 1 all contacts
  focus_repeat: true,
  focus_until: '0', // when a timed Focus Now ends (ms since 1970, as text); '0' = until turned off
  hide_lock: false, // hide who called on the lock screen
  app_lock: false, // ask for the screen lock / fingerprint to open the app
  missed_digest: true,
  retention_days: 0,
  onboarded: false,
  default_sim: null as string | null,
  skipped_version: null as string | null,
  update_error: null as string | null,
};

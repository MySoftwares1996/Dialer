import {DeviceEventEmitter, NativeModules} from 'react-native';
import type {CallEntry} from './logic/recents';
import type {ContactEntry} from './logic/contacts';
import type {Account, ContactApp, ContactForm} from './logic/contactForm';

/** Live call state pushed from the native CallManager. */
export interface Participant {
  key: number;
  label: string | null;
  canSplit: boolean;
  canDrop: boolean;
}
export interface CallUi {
  state: number;
  number: string;
  name: string | null;
  connectTimeMs: number;
  callCount: number;
  canMerge: boolean;
  isConference: boolean;
  canHold: boolean;
  heldLabel: string | null;
  simLabel: string | null;
  participants: Participant[];
}
export interface AudioState {
  route: number;
  mask: number;
  muted: boolean;
}
export interface EndedCall {
  number: string;
  name: string | null;
  durationSec: number;
  simId: string | null;
}
export interface Sim {
  id: string;
  label: string;
  number: string | null;
}
export interface UpdateInfo {
  version: string;
  notes: string;
  apkUrl: string;
  apkName: string;
  sizeBytes: number;
  sha256Url: string | null;
}
export interface RecordingFile {
  name: string;
  size: number;
  modified: number;
}
export interface BlockedEntry {
  id: number;
  number: string;
}
export interface VersionInfo {
  name: string;
  code: number;
  repo: string;
  sdk: number;
}

// android.telecom.Call states
export const CALL_STATE = {DIALING: 1, RINGING: 2, HOLDING: 3, ACTIVE: 4, DISCONNECTED: 7, CONNECTING: 9, DISCONNECTING: 10};
// android.telecom.CallAudioState routes
export const ROUTE = {EARPIECE: 1, BLUETOOTH: 2, WIRED: 4, SPEAKER: 8};

const N = NativeModules.Dialer;

function parse<T>(s: string | null | undefined): T | null {
  if (s == null) return null;
  try {
    return JSON.parse(s) as T;
  } catch {
    return null;
  }
}

/** Yes/no answers: a native error counts as "no", so no caller is left with an unhandled rejection. */
const yes = (p: Promise<unknown>) => (p as Promise<boolean>).then(v => v === true).catch(() => false);

/** Typed facade over the native "Dialer" module. Safe to import in tests: calls just reject if it's absent. */
export const Native = {
  recents: async () => parse<CallEntry[]>(await N.getRecents()) ?? [],
  contacts: async () => parse<ContactEntry[]>(await N.getContacts()) ?? [],
  // The app's own contact store: reading, editing and deleting never opens another Contacts app.
  contactFull: async (id: number) => parse<ContactForm>(await N.getContactFull(id)),
  contactApps: async (id: number) => parse<ContactApp[]>(await N.getContactApps(id)) ?? [],
  openContactAction: (dataId: number, mime: string) => yes(N.openContactAction(dataId, mime)),
  contactAccounts: async () => parse<Account[]>(await N.getContactAccounts()) ?? [],
  /** Saves the editor form; `contactId` is the contact's id after the write (it can change when a name changes). */
  saveContact: async (form: Record<string, unknown>) => {
    const r = parse<{contactId: number; photoFailed: boolean}>(await N.saveContact(JSON.stringify(form)));
    if (!r) throw new Error('No answer from the contact store.');
    return r;
  },
  linkContacts: (ids: number[]) => yes(N.linkContacts(JSON.stringify(ids))),
  deleteContact: (id: number) => yes(N.deleteContact(id)),
  pickPhoto: () => N.pickPhoto() as Promise<string | null>,
  pickRingtone: async (current: string | null) => parse<{uri: string | null; title: string | null}>(await N.pickRingtone(current)),
  watchData: () => N.startWatchingData() as Promise<boolean>,

  sims: async () => parse<Sim[]>(await N.getSims()) ?? [],
  placeCall: (number: string, simId: string | null) => N.placeCall(number, simId) as Promise<boolean>,
  placeVoicemail: () => N.placeVoicemail() as Promise<boolean>,
  isEmergency: (number: string) => yes(N.isEmergencyNumber(number)),

  callState: async () => parse<CallUi>(await N.getCallState()),
  callAudio: async () => parse<AudioState>(await N.getCallAudio()),
  ended: async () => parse<EndedCall>(await N.getEnded()),
  answer: () => N.answer() as Promise<boolean>,
  hangUp: () => N.hangUp() as Promise<boolean>,
  rejectWithMessage: (t: string) => N.rejectWithMessage(t) as Promise<boolean>,
  toggleHold: () => N.toggleHold() as Promise<boolean>,
  merge: () => N.merge() as Promise<boolean>,
  swap: () => N.swap() as Promise<boolean>,
  setMuted: (m: boolean) => N.setMuted(m) as Promise<boolean>,
  setRoute: (r: number) => N.setRoute(r) as Promise<boolean>,
  sendDtmf: (d: string) => N.sendDtmf(d) as Promise<boolean>,
  splitParticipant: (k: number) => N.splitParticipant(k) as Promise<boolean>,
  dropParticipant: (k: number) => N.dropParticipant(k) as Promise<boolean>,
  clearEnded: () => N.clearEnded() as Promise<boolean>,
  startRecording: (label: string) => N.startRecording(label) as Promise<boolean>,
  stopRecording: () => N.stopRecording() as Promise<boolean>,
  isRecording: () => N.isRecording() as Promise<boolean>,
  openInCall: () => N.openInCall() as Promise<boolean>,
  openKeypad: () => N.openKeypad() as Promise<boolean>,
  closeInCall: () => N.closeInCall() as Promise<boolean>,

  isDefaultDialer: () => yes(N.isDefaultDialer()),
  requestDefaultDialer: () => yes(N.requestDefaultDialer()),
  sendSms: (n: string) => N.sendSms(n) as Promise<boolean>,
  setStarred: (id: number, on: boolean) => yes(N.setStarred(id, on)),
  deleteCallLog: (ids: number[]) => yes(N.deleteCallLog(JSON.stringify(ids))),
  shareText: (t: string) => N.shareText(t) as Promise<boolean>,
  shareCsv: (csv: string) => N.shareCsv(csv) as Promise<boolean>,
  /** Whether Dialer may draw the call pill and pop-up over other apps. */
  overlayAllowed: () => N.overlayAllowed() as Promise<boolean>,
  requestOverlay: () => N.requestOverlay() as Promise<boolean>,
  openSoundSettings: () => N.openSoundSettings() as Promise<boolean>,
  openSystemScreen: (kind: 'mobile' | 'bluetooth' | 'sound' | 'wireless') => N.openSystemScreen(kind) as Promise<boolean>,
  openAppSettings: () => N.openAppSettings() as Promise<boolean>,
  openUrl: (u: string) => N.openUrl(u) as Promise<boolean>,
  playTone: (d: string) => N.playTone(d) as Promise<boolean>,
  vibrate: (ms = 160) => { try { N.vibrate(ms).catch(() => {}); } catch {} },
  haptic: () => N.haptic() as Promise<boolean>,
  copyText: (text: string) => yes(N.copyText(text)),
  isLocked: () => yes(N.isLocked()),
  remindLater: (number: string, name: string | null, minutes: number) => N.remindLater(number, name, minutes) as Promise<boolean>,
  hasPermission: (p: string) => yes(N.hasPermission(p)),

  /** The numbers (of those given) that the spam rules or the community list flag. */
  spamNumbers: async (numbers: string[]) => parse<string[]>(await N.spamNumbers(JSON.stringify(numbers))) ?? [],
  canBlock: () => yes(N.canBlockNumbers()),
  blocked: async () => parse<BlockedEntry[]>(await N.getBlocked()) ?? [],
  block: (n: string) => yes(N.blockNumber(n)),
  unblock: (n: string) => yes(N.unblockNumber(n)),

  prefs: async () => parse<Record<string, unknown>>(await N.getPrefs()) ?? {},
  setBool: (k: string, v: boolean) => N.setBoolPref(k, v) as Promise<boolean>,
  setInt: (k: string, v: number) => N.setIntPref(k, v) as Promise<boolean>,
  setString: (k: string, v: string | null) => N.setStringPref(k, v) as Promise<boolean>,
  rescheduleUpdates: () => N.rescheduleUpdates() as Promise<boolean>,

  recordings: async () => parse<RecordingFile[]>(await N.getRecordings()) ?? [],
  deleteRecording: (n: string) => yes(N.deleteRecording(n)),
  openRecording: (n: string, share: boolean) => N.openRecording(n, share) as Promise<boolean>,
  purgeRecordings: () => N.purgeRecordings() as Promise<number>,

  checkForUpdate: async () => parse<UpdateInfo>(await N.checkForUpdate()),
  downloadAndInstall: (info: UpdateInfo) => N.downloadAndInstall(JSON.stringify(info)) as Promise<boolean>,
  canRequestInstalls: () => yes(N.canRequestInstalls()),
  openInstallSettings: () => N.openInstallSettings() as Promise<boolean>,

  version: async () => parse<VersionInfo>(await N.getVersionInfo()),
  /** Adds a line to the on-phone activity log (Settings > About > Diagnostics). Never throws. */
  /** Asks for the phone's fingerprint, face or screen lock. 'unavailable' when the phone has none set up. */
  authenticate: (title: string) => N.authenticate(title) as Promise<'ok' | 'failed' | 'unavailable'>,
  saveBackupFile: (name: string, text: string) => yes(N.saveBackupFile(name, text)),
  openBackupFile: () => N.openBackupFile() as Promise<string | null>,
  readClipboard: () => N.readClipboard() as Promise<string | null>,
  log: (tag: string, msg: string) => { try { N.appLog(tag, msg).catch(() => {}); } catch {} },
  activityLog: () => N.getAppLog() as Promise<string>,
  clearActivityLog: () => N.clearAppLog() as Promise<boolean>,
  shareActivityLog: () => N.shareAppLog() as Promise<boolean>,
  lastCrash: () => N.getLastCrash() as Promise<string | null>,
  clearCrash: () => N.clearCrash() as Promise<boolean>,
  shareCrash: () => N.shareCrash() as Promise<boolean>,
};

/** Subscribe to a native event whose payload is a JSON string (or null). Returns an unsubscribe function. */
export function onNative<T>(event: string, handler: (value: T | null) => void): () => void {
  const sub = DeviceEventEmitter.addListener(event, (payload: string | null) => handler(parse<T>(payload)));
  return () => sub.remove();
}
export function onNativeRaw(event: string, handler: (payload: string | null) => void): () => void {
  const sub = DeviceEventEmitter.addListener(event, handler);
  return () => sub.remove();
}

/** For failures that are safe to ignore: leaves a line in the activity log instead of hiding them. */
export const quiet = (e: unknown) => Native.log('ignored', String((e as {message?: string})?.message ?? e).slice(0, 160));

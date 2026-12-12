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

/** Typed facade over the native "Dialer" module. Safe to import in tests: calls just reject if it's absent. */
export const Native = {
  recents: async () => parse<CallEntry[]>(await N.getRecents()) ?? [],
  contacts: async () => parse<ContactEntry[]>(await N.getContacts()) ?? [],
  // The app's own contact store: reading, editing and deleting never opens another Contacts app.
  contactFull: async (id: number) => parse<ContactForm>(await N.getContactFull(id)),
  contactApps: async (id: number) => parse<ContactApp[]>(await N.getContactApps(id)) ?? [],
  openContactAction: (dataId: number, mime: string) => N.openContactAction(dataId, mime) as Promise<boolean>,
  contactAccounts: async () => parse<Account[]>(await N.getContactAccounts()) ?? [],
  saveContact: (form: Record<string, unknown>) => N.saveContact(JSON.stringify(form)) as Promise<number>,
  deleteContact: (id: number) => N.deleteContact(id) as Promise<boolean>,
  pickPhoto: () => N.pickPhoto() as Promise<string | null>,
  pickRingtone: async (current: string | null) => parse<{uri: string | null; title: string | null}>(await N.pickRingtone(current)),
  watchData: () => N.startWatchingData() as Promise<boolean>,

  sims: async () => parse<Sim[]>(await N.getSims()) ?? [],
  placeCall: (number: string, simId: string | null) => N.placeCall(number, simId) as Promise<boolean>,
  placeVoicemail: () => N.placeVoicemail() as Promise<boolean>,
  isEmergency: (number: string) => N.isEmergencyNumber(number) as Promise<boolean>,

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

  isDefaultDialer: () => N.isDefaultDialer() as Promise<boolean>,
  requestDefaultDialer: () => N.requestDefaultDialer() as Promise<boolean>,
  sendSms: (n: string) => N.sendSms(n) as Promise<boolean>,
  setStarred: (id: number, on: boolean) => N.setStarred(id, on) as Promise<boolean>,
  deleteCallLog: (ids: number[]) => N.deleteCallLog(JSON.stringify(ids)) as Promise<boolean>,
  shareText: (t: string) => N.shareText(t) as Promise<boolean>,
  shareCsv: (csv: string) => N.shareCsv(csv) as Promise<boolean>,
  openSoundSettings: () => N.openSoundSettings() as Promise<boolean>,
  openAppSettings: () => N.openAppSettings() as Promise<boolean>,
  openUrl: (u: string) => N.openUrl(u) as Promise<boolean>,
  playTone: (d: string) => N.playTone(d) as Promise<boolean>,
  haptic: () => N.haptic() as Promise<boolean>,
  copyText: (text: string) => N.copyText(text) as Promise<boolean>,
  isLocked: () => N.isLocked() as Promise<boolean>,
  remindLater: (number: string, name: string | null, minutes: number) => N.remindLater(number, name, minutes) as Promise<boolean>,
  hasPermission: (p: string) => N.hasPermission(p) as Promise<boolean>,

  canBlock: () => N.canBlockNumbers() as Promise<boolean>,
  blocked: async () => parse<BlockedEntry[]>(await N.getBlocked()) ?? [],
  block: (n: string) => N.blockNumber(n) as Promise<boolean>,
  unblock: (n: string) => N.unblockNumber(n) as Promise<boolean>,

  prefs: async () => parse<Record<string, unknown>>(await N.getPrefs()) ?? {},
  setBool: (k: string, v: boolean) => N.setBoolPref(k, v) as Promise<boolean>,
  setInt: (k: string, v: number) => N.setIntPref(k, v) as Promise<boolean>,
  setString: (k: string, v: string | null) => N.setStringPref(k, v) as Promise<boolean>,
  rescheduleUpdates: () => N.rescheduleUpdates() as Promise<boolean>,

  recordings: async () => parse<RecordingFile[]>(await N.getRecordings()) ?? [],
  deleteRecording: (n: string) => N.deleteRecording(n) as Promise<boolean>,
  openRecording: (n: string, share: boolean) => N.openRecording(n, share) as Promise<boolean>,
  purgeRecordings: () => N.purgeRecordings() as Promise<number>,

  checkForUpdate: async () => parse<UpdateInfo>(await N.checkForUpdate()),
  downloadAndInstall: (info: UpdateInfo) => N.downloadAndInstall(JSON.stringify(info)) as Promise<boolean>,
  canRequestInstalls: () => N.canRequestInstalls() as Promise<boolean>,
  openInstallSettings: () => N.openInstallSettings() as Promise<boolean>,

  version: async () => parse<VersionInfo>(await N.getVersionInfo()),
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

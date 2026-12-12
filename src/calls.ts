import {useEffect, useState} from 'react';
import {AudioState, CallUi, EndedCall, Native, onNative} from './native';

/** Live call / audio / ended / recording state mirrored from the native CallManager. */
export function useCallState() {
  const [ui, setUi] = useState<CallUi | null>(null);
  const [audio, setAudio] = useState<AudioState | null>(null);
  const [ended, setEnded] = useState<EndedCall | null>(null);
  const [recording, setRecording] = useState(false);

  useEffect(() => {
    let alive = true;
    // A live event always wins over the initial read, which may answer after a newer event arrived.
    const live = {ui: false, audio: false, ended: false, rec: false};
    const offs = [
      onNative<CallUi>('callState', v => {
        console.log(`[call] js got state=${v?.state ?? 'none'}`);
        live.ui = true;
        setUi(v);
      }),
      onNative<AudioState>('callAudio', v => { live.audio = true; setAudio(v); }),
      onNative<EndedCall>('callEnded', v => { live.ended = true; setEnded(v); }),
      onNative<boolean>('recording', v => { live.rec = true; setRecording(v === true); }),
    ];
    Native.callState().then(v => alive && !live.ui && setUi(v)).catch(() => {});
    Native.callAudio().then(v => alive && !live.audio && setAudio(v)).catch(() => {});
    Native.ended().then(v => alive && !live.ended && setEnded(v)).catch(() => {});
    Native.isRecording().then(v => alive && !live.rec && setRecording(v)).catch(() => {});
    return () => {
      alive = false;
      offs.forEach(o => o());
    };
  }, []);

  return {ui, audio, ended, recording};
}

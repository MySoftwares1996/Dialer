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
    Native.callState().then(v => alive && setUi(v)).catch(() => {});
    Native.callAudio().then(v => alive && setAudio(v)).catch(() => {});
    Native.ended().then(v => alive && setEnded(v)).catch(() => {});
    Native.isRecording().then(v => alive && setRecording(v)).catch(() => {});
    const offs = [
      onNative<CallUi>('callState', setUi),
      onNative<AudioState>('callAudio', setAudio),
      onNative<EndedCall>('callEnded', setEnded),
      onNative<boolean>('recording', v => setRecording(v === true)),
    ];
    return () => {
      alive = false;
      offs.forEach(o => o());
    };
  }, []);

  return {ui, audio, ended, recording};
}

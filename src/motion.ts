import {AccessibilityInfo} from 'react-native';

let reduced = false;
AccessibilityInfo.isReduceMotionEnabled().then(v => { reduced = v; }).catch(() => {});
AccessibilityInfo.addEventListener('reduceMotionChanged', v => { reduced = v; });

/** An animation length that honours the phone's "remove animations" setting (instant when it is on). */
export const motionMs = (ms: number): number => (reduced ? 0 : ms);

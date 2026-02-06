import { NativeEventEmitter, NativeModules, Platform } from "react-native";

const LINKING_ERROR =
  "The native module 'FindrAudioSampling' is not linked. Run 'npx expo prebuild' and rebuild the Android app.";

export type AudioSamplingOptions = {
  threshold?: number;
  sampleRate?: number;
  riseRatio?: number;
  decayRatio?: number;
  minDelta?: number;
  decayWindowMs?: number;
};

export type AudioSpikeEvent = {
  peak: number;
};

const moduleProxy = NativeModules.FindrAudioSampling
  ? NativeModules.FindrAudioSampling
  : new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR);
        },
      },
    );

const emitter = new NativeEventEmitter(moduleProxy);

export const AUDIO_SPIKE_EVENT = "FindrAudioSpike";

export function addAudioSpikeListener(
  handler: (event: AudioSpikeEvent) => void,
) {
  if (Platform.OS !== "android") {
    return { remove() {} };
  }
  return emitter.addListener(AUDIO_SPIKE_EVENT, handler);
}

export async function startAudioSampling(options?: AudioSamplingOptions) {
  if (Platform.OS !== "android") return false;
  return moduleProxy.start(options ?? {});
}

export async function stopAudioSampling() {
  if (Platform.OS !== "android") return false;
  return moduleProxy.stop();
}

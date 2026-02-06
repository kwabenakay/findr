import { NativeModules, Platform } from "react-native";

const LINKING_ERROR =
  "The native module 'FindrAlarmStrobe' is not linked. Run 'npx expo prebuild' and rebuild the Android app.";

type AlarmStrobeModule = {
  ensureAlarmAudible: () => Promise<boolean>;
  hasNotificationPolicyAccess: () => Promise<boolean>;
  requestNotificationPolicyAccess: () => Promise<boolean>;
  startStrobe: (options?: {
    intervalMs?: number;
    durationMs?: number;
  }) => Promise<boolean>;
  stopStrobe: () => Promise<boolean>;
};

const moduleProxy: AlarmStrobeModule = NativeModules.FindrAlarmStrobe
  ? NativeModules.FindrAlarmStrobe
  : (new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR);
        },
      },
    ) as AlarmStrobeModule);

export async function ensureAlarmAudible() {
  if (Platform.OS !== "android") return false;
  return moduleProxy.ensureAlarmAudible();
}

export async function hasNotificationPolicyAccess() {
  if (Platform.OS !== "android") return false;
  return moduleProxy.hasNotificationPolicyAccess();
}

export async function requestNotificationPolicyAccess() {
  if (Platform.OS !== "android") return false;
  return moduleProxy.requestNotificationPolicyAccess();
}

export async function startStrobe(options?: {
  intervalMs?: number;
  durationMs?: number;
}) {
  if (Platform.OS !== "android") return false;
  return moduleProxy.startStrobe(options ?? {});
}

export async function stopStrobe() {
  if (Platform.OS !== "android") return false;
  return moduleProxy.stopStrobe();
}

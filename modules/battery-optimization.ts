import { NativeModules, Platform } from "react-native";

const LINKING_ERROR =
  "The native module 'FindrBatteryOptimization' is not linked. Run 'npx expo prebuild' and rebuild your native app.";

type BatteryOptimizationModule = {
  isIgnoringBatteryOptimizations: () => Promise<boolean>;
  requestIgnoreBatteryOptimizations: () => Promise<boolean>;
};

const moduleProxy: BatteryOptimizationModule =
  NativeModules.FindrBatteryOptimization
    ? NativeModules.FindrBatteryOptimization
    : (new Proxy(
        {},
        {
          get() {
            throw new Error(LINKING_ERROR);
          },
        },
      ) as BatteryOptimizationModule);

export async function isIgnoringBatteryOptimizations() {
  if (Platform.OS !== "android") return true;
  return moduleProxy.isIgnoringBatteryOptimizations();
}

export async function requestIgnoreBatteryOptimizations() {
  if (Platform.OS !== "android") return false;
  return moduleProxy.requestIgnoreBatteryOptimizations();
}

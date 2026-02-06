import { Stack } from "expo-router";
import { useEffect } from "react";
import { Alert, Platform } from "react-native";

import {
  isIgnoringBatteryOptimizations,
  requestIgnoreBatteryOptimizations,
} from "@/modules/battery-optimization";
import { startForegroundService } from "@/modules/foreground-service";

async function ensureAndroidServices() {
  if (Platform.OS !== "android") return;

  try {
    await startForegroundService({
      title: "Findr is active",
      message: "Listening for sound spikes to help you locate items.",
      channelId: "findr-service",
      channelName: "Findr Background",
      channelDescription: "Keeps Findr running while the app is closed.",
      importance: "high",
      ongoing: true,
    });
  } catch {
    // Ignore startup issues; UI will still render.
  }

  try {
    const ignoring = await isIgnoringBatteryOptimizations();
    if (ignoring) return;

    Alert.alert(
      "Allow Findr to run in the background",
      "Findr needs battery optimization disabled to keep listening after the app is closed.",
      [
        { text: "Later", style: "cancel" },
        {
          text: "Allow",
          onPress: () => {
            requestIgnoreBatteryOptimizations().catch(() => undefined);
          },
        },
      ],
    );
  } catch {
    // Ignore battery optimization errors.
  }
}

export default function RootLayout() {
  useEffect(() => {
    ensureAndroidServices();
  }, []);

  return <Stack screenOptions={{ headerShown: false }} />;
}

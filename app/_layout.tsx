import { useEffect } from 'react';
import { DarkTheme, DefaultTheme, ThemeProvider } from '@react-navigation/native';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { PermissionsAndroid, Platform } from 'react-native';
import 'react-native-reanimated';

import { useColorScheme } from '@/hooks/use-color-scheme';
import { startForegroundService, stopForegroundService } from '@/modules/foreground-service';

export const unstable_settings = {
  anchor: '(tabs)',
};

export default function RootLayout() {
  const colorScheme = useColorScheme();

  useEffect(() => {
    if (Platform.OS !== 'android') {
      return;
    }

    let canceled = false;

    const run = async () => {
      try {
        if (Platform.Version >= 33) {
          await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
        }

        if (!canceled) {
          await startForegroundService({
            title: 'Findr is active',
            message: 'Keeping device sensors ready for quick discovery.',
            channelId: 'findr.foreground.channel',
            channelName: 'Findr Background Activity',
            channelDescription: 'Prevents the app from being killed while you use Findr.',
            importance: 'low',
            ongoing: true,
          });
        }
      } catch (error) {
        console.warn('Failed to start foreground service', error);
      }
    };

    run();

    return () => {
      canceled = true;
      stopForegroundService().catch((error) => {
        console.warn('Failed to stop foreground service', error);
      });
    };
  }, []);

  return (
    <ThemeProvider value={colorScheme === 'dark' ? DarkTheme : DefaultTheme}>
      <Stack>
        <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
        <Stack.Screen name="modal" options={{ presentation: 'modal', title: 'Modal' }} />
      </Stack>
      <StatusBar style="auto" />
    </ThemeProvider>
  );
}

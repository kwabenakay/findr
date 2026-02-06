import { NativeModules, Platform } from 'react-native'

const LINKING_ERROR =
  "The native module 'FindrForegroundService' is not linked. Make sure you ran 'npx expo prebuild' after adding the Android native files."

type Importance = 'max' | 'high' | 'default' | 'low' | 'min'

export type ForegroundServiceOptions = {
  title?: string
  message?: string
  channelId?: string
  channelName?: string
  channelDescription?: string
  importance?: Importance
  ongoing?: boolean
}

const moduleProxy = NativeModules.FindrForegroundService
  ? NativeModules.FindrForegroundService
  : new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR)
        },
      },
    )

export async function startForegroundService(options?: ForegroundServiceOptions) {
  if (Platform.OS !== 'android') return
  await moduleProxy.start(options ?? {})
}

export async function stopForegroundService() {
  if (Platform.OS !== 'android') return
  await moduleProxy.stop()
}

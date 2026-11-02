import { useSyncExternalStore } from 'react'
import { detectPlatform, isStandalone } from './platform'
import { getInstallPromptState, promptInstall, subscribeInstallPrompt } from './installPrompt'

/** Estado de la instalación de la PWA para pintar la hoja «Instalar app». */
export function useInstallApp() {
  const { deferred, installed } = useSyncExternalStore(subscribeInstallPrompt, getInstallPromptState)
  return {
    platform: detectPlatform(),
    standalone: installed || isStandalone(),
    canPrompt: Boolean(deferred),
    install: promptInstall,
  }
}

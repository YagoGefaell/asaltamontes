import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach } from 'vitest'
import i18n, { LANGUAGE_KEY } from '../i18n/index.js'

// The tests read the Spanish texts (T131): jsdom's browser is en-US, so every test starts in Spanish whatever it changed
beforeEach(() => {
  if (i18n.language !== 'es') i18n.changeLanguage('es')
})

afterEach(() => {
  cleanup()
  try {
    window.localStorage.removeItem(LANGUAGE_KEY)
  } catch {
    /* no storage */
  }
})

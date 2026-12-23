// Interface languages (T131, D-084). Spanish is the default and the reference: every new text is written first in es.json,
// then in the other dictionaries (i18n.test.js fails when a key is missing in one of them). Adding a language is adding its
// JSON file here and to LANGUAGES, plus the backend list (user/domain/SupportedLocales.java).
import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import es from './es.json'
import en from './en.json'

export const DEFAULT_LANGUAGE = 'es'

// Each name in its own language, so she recognises hers whatever the interface is in
export const LANGUAGES = [
  { code: 'es', name: 'Español' },
  { code: 'en', name: 'English' },
]

// Kept by storage.clearAppData (DEVICE_KEYS in utils/helpers.js): the screens without a session use it too
export const LANGUAGE_KEY = 'asaltamontes.language'

export const isSupportedLanguage = (code) => LANGUAGES.some((language) => language.code === code)

function savedLanguage() {
  try {
    return window.localStorage.getItem(LANGUAGE_KEY)
  } catch {
    return null
  }
}

/** What she chose on this device, else the first browser language we have («en-GB» → en), else Spanish. */
export function initialLanguage() {
  const saved = savedLanguage()
  if (isSupportedLanguage(saved)) return saved
  const browser = typeof navigator === 'undefined' ? [] : (navigator.languages ?? [navigator.language])
  const match = browser.map((tag) => String(tag ?? '').toLowerCase().split('-')[0]).find(isSupportedLanguage)
  return match ?? DEFAULT_LANGUAGE
}

const syncDocument = (language) => {
  if (typeof document !== 'undefined') document.documentElement.lang = language
}

i18n.on('languageChanged', syncDocument)

i18n.use(initReactI18next).init({
  resources: { es: { translation: es }, en: { translation: en } },
  lng: initialLanguage(),
  fallbackLng: DEFAULT_LANGUAGE,
  supportedLngs: LANGUAGES.map((language) => language.code),
  // Both dictionaries are bundled, so the first render already has the texts (no Suspense, no flash)
  initAsync: false,
  interpolation: { escapeValue: false },
  react: { useSuspense: false },
})
syncDocument(i18n.language)

/** Changes the interface at once and remembers it on this device. The account copy is saved by whoever calls it. */
export function setLanguage(code) {
  if (!isSupportedLanguage(code)) return
  try {
    window.localStorage.setItem(LANGUAGE_KEY, code)
  } catch {
    /* only this device forgets it */
  }
  if (i18n.language !== code) i18n.changeLanguage(code)
}

export const currentLanguage = () => (isSupportedLanguage(i18n.language) ? i18n.language : DEFAULT_LANGUAGE)

export default i18n

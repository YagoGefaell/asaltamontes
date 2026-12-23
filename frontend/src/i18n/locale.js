import { currentLanguage } from './index.js'

// The regional variant each interface language formats dates and numbers with: Spain's for Spanish, and British English
// for English (day before month and a 24-hour clock, like the rest of the app)
const INTL_LOCALES = { es: 'es-ES', en: 'en-GB' }

/** The locale to give `Intl` and `toLocale*` for the active interface language (T131). Read it when formatting, not once. */
export const intlLocale = () => INTL_LOCALES[currentLanguage()] ?? INTL_LOCALES.es

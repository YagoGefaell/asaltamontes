import { afterEach, describe, expect, it, vi } from 'vitest'
import es from './es.json'
import en from './en.json'
import i18n, { LANGUAGE_KEY, initialLanguage, setLanguage } from './index.js'
import { intlLocale } from './locale.js'

const keys = (dictionary, prefix = '') =>
  Object.entries(dictionary).flatMap(([key, value]) =>
    value && typeof value === 'object' ? keys(value, `${prefix}${key}.`) : [`${prefix}${key}`])

const placeholders = (text) => [...String(text).matchAll(/{{\s*(\w+)\s*}}|<(\w+)>/g)].map((m) => m[1] ?? m[2]).sort()

const valueAt = (dictionary, path) => path.split('.').reduce((node, key) => node[key], dictionary)

describe('dictionaries', () => {
  it('es.json and en.json have the same keys', () => {
    const esKeys = keys(es).sort()
    const enKeys = keys(en).sort()
    expect(esKeys.filter((key) => !enKeys.includes(key))).toEqual([])
    expect(enKeys.filter((key) => !esKeys.includes(key))).toEqual([])
  })

  it('each translation keeps the variables and tags of the Spanish text', () => {
    for (const key of keys(es)) {
      expect(placeholders(valueAt(en, key)), key).toEqual(placeholders(valueAt(es, key)))
    }
  })
})

describe('language', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  const stubBrowser = (languages) =>
    vi.stubGlobal('navigator', { ...navigator, languages, language: languages[0] })

  it('starts in the browser language when it is one of ours', () => {
    stubBrowser(['en-GB', 'es'])
    expect(initialLanguage()).toBe('en')
  })

  it('starts in Spanish when the browser has none of ours', () => {
    stubBrowser(['fr-FR', 'de'])
    expect(initialLanguage()).toBe('es')
  })

  it('what she chose on this device wins over the browser', () => {
    stubBrowser(['en-US'])
    window.localStorage.setItem(LANGUAGE_KEY, 'es')
    expect(initialLanguage()).toBe('es')
  })

  it('ignores a saved language we do not have', () => {
    stubBrowser(['fr'])
    window.localStorage.setItem(LANGUAGE_KEY, 'xx')
    expect(initialLanguage()).toBe('es')
  })

  it('changing it changes the texts, <html lang>, the Intl locale and remembers it', () => {
    expect(document.documentElement.lang).toBe('es')
    expect(intlLocale()).toBe('es-ES')

    setLanguage('en')

    expect(i18n.t('nav.home')).toBe('Home')
    expect(document.documentElement.lang).toBe('en')
    expect(intlLocale()).toBe('en-GB')
    expect(window.localStorage.getItem(LANGUAGE_KEY)).toBe('en')
  })

  it('does not change to a language we do not have', () => {
    setLanguage('xx')
    expect(i18n.language).toBe('es')
    expect(window.localStorage.getItem(LANGUAGE_KEY)).toBeNull()
  })
})

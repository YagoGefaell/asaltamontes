import { describe, expect, it } from 'vitest'
import { readRuntimeConfig } from './runtimeConfig.js'

const NO_SENTRY = { sentryDsn: '', sentryEnvironment: '', sentryRelease: '' }

describe('readRuntimeConfig', () => {
  it('falls back to the build-time values without config.js', () => {
    expect(readRuntimeConfig({}, { VITE_GOOGLE_CLIENT_ID: 'build-id' })).toEqual({
      googleClientId: 'build-id', pwaDisabled: false, pwaKillSwitch: false, ...NO_SENTRY,
    })
  })

  it('is empty and off with nothing at all', () => {
    expect(readRuntimeConfig({}, {})).toEqual({ googleClientId: '', pwaDisabled: false, pwaKillSwitch: false, ...NO_SENTRY })
    expect(readRuntimeConfig(null, undefined).googleClientId).toBe('')
  })

  it('the empty default config.js keeps the build-time values', () => {
    const win = { __APP_CONFIG__: {} }
    expect(readRuntimeConfig(win, { VITE_GOOGLE_CLIENT_ID: 'build-id', VITE_PWA_DISABLED: 'true' }))
      .toMatchObject({ googleClientId: 'build-id', pwaDisabled: true })
  })

  it('runtime values win over the build-time ones', () => {
    const win = { __APP_CONFIG__: { googleClientId: 'runtime-id', pwaDisabled: 'true' } }
    expect(readRuntimeConfig(win, { VITE_GOOGLE_CLIENT_ID: 'build-id' }))
      .toEqual({ googleClientId: 'runtime-id', pwaDisabled: true, pwaKillSwitch: false, ...NO_SENTRY })
  })

  it('a blank runtime client id does not hide the build-time one', () => {
    expect(readRuntimeConfig({ __APP_CONFIG__: { googleClientId: '  ' } }, { VITE_GOOGLE_CLIENT_ID: 'b' }).googleClientId).toBe('b')
  })

  it('accepts the strings written by nginx and ignores anything else', () => {
    expect(readRuntimeConfig({ __APP_CONFIG__: { pwaDisabled: 'true' } }, {}).pwaDisabled).toBe(true)
    expect(readRuntimeConfig({ __APP_CONFIG__: { pwaDisabled: 'false', pwaKillSwitch: 'yes' } }, {}))
      .toMatchObject({ pwaDisabled: false, pwaKillSwitch: false })
    expect(readRuntimeConfig({ __APP_CONFIG__: { googleClientId: 42 } }, {}).googleClientId).toBe('')
  })

  it('the kill switch wins over disabled', () => {
    expect(readRuntimeConfig({ __APP_CONFIG__: { pwaDisabled: 'true', pwaKillSwitch: 'true' } }, {}))
      .toMatchObject({ pwaDisabled: false, pwaKillSwitch: true })
  })

  describe('Sentry (T27c)', () => {
    const DSN = 'https://abc123@o1.ingest.de.sentry.io/456'

    it('reads the DSN, environment and release written by nginx', () => {
      const win = { __APP_CONFIG__: { sentryDsn: DSN, sentryEnvironment: 'staging', sentryRelease: 'v1.2.3' } }
      expect(readRuntimeConfig(win, {})).toMatchObject({ sentryDsn: DSN, sentryEnvironment: 'staging', sentryRelease: 'v1.2.3' })
    })

    it('is off without values, and the empty default config.js keeps it off', () => {
      expect(readRuntimeConfig({}, {})).toMatchObject(NO_SENTRY)
      expect(readRuntimeConfig({ __APP_CONFIG__: { sentryDsn: '' } }, {})).toMatchObject(NO_SENTRY)
    })

    it('the build-time values only count when the runtime has none (npm run dev)', () => {
      const env = { VITE_SENTRY_DSN: DSN, VITE_SENTRY_ENVIRONMENT: 'dev' }
      expect(readRuntimeConfig({}, env)).toMatchObject({ sentryDsn: DSN, sentryEnvironment: 'dev' })
      const other = 'https://zzz@o2.ingest.de.sentry.io/9'
      expect(readRuntimeConfig({ __APP_CONFIG__: { sentryDsn: other } }, env).sentryDsn).toBe(other)
    })

    it('ignores invalid values: not https, wrong shape, quotes, scripts, non strings', () => {
      for (const bad of ['http://abc@o1.ingest.de.sentry.io/456', 'https://o1.ingest.de.sentry.io/456', 'https://a@h/1"};alert(1);//',
        'https://a@h/1 2', 'javascript:alert(1)', 'https://a@h/x', 42, null, {}]) {
        expect(readRuntimeConfig({ __APP_CONFIG__: { sentryDsn: bad } }, {}).sentryDsn, String(bad)).toBe('')
      }
      const win = { __APP_CONFIG__: { sentryEnvironment: 'a b', sentryRelease: 'v1";x' } }
      expect(readRuntimeConfig(win, {})).toMatchObject({ sentryEnvironment: '', sentryRelease: '' })
    })
  })
})

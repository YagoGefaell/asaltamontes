import { describe, expect, it } from 'vitest'
import { readRuntimeConfig } from './runtimeConfig.js'

describe('readRuntimeConfig', () => {
  it('falls back to the build-time values without config.js', () => {
    expect(readRuntimeConfig({}, { VITE_GOOGLE_CLIENT_ID: 'build-id' })).toEqual({
      googleClientId: 'build-id', pwaDisabled: false, pwaKillSwitch: false,
    })
  })

  it('is empty and off with nothing at all', () => {
    expect(readRuntimeConfig({}, {})).toEqual({ googleClientId: '', pwaDisabled: false, pwaKillSwitch: false })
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
      .toEqual({ googleClientId: 'runtime-id', pwaDisabled: true, pwaKillSwitch: false })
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
})

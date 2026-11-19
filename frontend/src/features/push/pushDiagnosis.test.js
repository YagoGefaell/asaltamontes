import { beforeEach, describe, expect, it, vi } from 'vitest'
import { diagnosePush, pushProblem } from './pushDiagnosis.js'
import * as service from './push.service.js'
import * as webPush from './webPush.js'

vi.mock('./push.service.js', () => ({ getWebPushConfigRequest: vi.fn() }))
vi.mock('./webPush.js', () => ({ currentSubscription: vi.fn(), pushWorkerState: vi.fn() }))

const ANDROID = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0 Mobile Safari/537.36'
const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1'

function fakeWindow({ userAgent = ANDROID, permission = 'granted', standalone = false, push = true } = {}) {
  const win = {
    navigator: { userAgent, standalone, ...(push ? { serviceWorker: {} } : {}) },
    Notification: { permission },
    matchMedia: () => ({ matches: standalone }),
  }
  if (push) win.PushManager = function PushManager() {}
  return win
}

const OK = { ios: false, installed: false, supported: true, permission: 'granted', subscribed: true, worker: 'ok', server: 'on' }

describe('diagnosePush', () => {
  beforeEach(() => {
    service.getWebPushConfigRequest.mockResolvedValue({ enabled: true, publicKey: 'k' })
    webPush.currentSubscription.mockResolvedValue({ endpoint: 'x' })
    webPush.pushWorkerState.mockResolvedValue('ok')
  })

  it('looks at every link of the chain', async () => {
    await expect(diagnosePush(fakeWindow())).resolves.toEqual(OK)
  })

  it('an iPhone outside the home screen has no push and says so', async () => {
    const found = await diagnosePush(fakeWindow({ userAgent: IPHONE, push: false }))
    expect(found).toMatchObject({ ios: true, installed: false, supported: false, permission: 'unsupported', subscribed: false })
    expect(webPush.currentSubscription).not.toHaveBeenCalled()
  })

  it('a server that does not answer is unknown, not off', async () => {
    service.getWebPushConfigRequest.mockRejectedValue(new Error('offline'))
    await expect(diagnosePush(fakeWindow())).resolves.toMatchObject({ server: 'unknown' })
    service.getWebPushConfigRequest.mockResolvedValue({ enabled: false })
    await expect(diagnosePush(fakeWindow())).resolves.toMatchObject({ server: 'off' })
  })
})

describe('pushProblem', () => {
  it.each([
    [{ ...OK, ios: true, installed: false, supported: false }, 'install', 'pantalla de inicio'],
    [{ ...OK, supported: false }, 'unsupported', 'no puede recibir'],
    [{ ...OK, server: 'off' }, 'server-off', 'no tiene los avisos configurados'],
    [{ ...OK, ios: true, installed: true, permission: 'denied' }, 'denied', 'Ajustes de iOS'],
    [{ ...OK, permission: 'denied' }, 'denied', 'ajustes del navegador'],
    [{ ...OK, permission: 'default', subscribed: false }, 'off', 'no están activados'],
    [{ ...OK, subscribed: false }, 'off', 'no están activados'],
    [{ ...OK, worker: 'waiting' }, 'worker', 'actualizarse'],
    [{ ...OK, worker: 'outdated' }, 'worker', 'actualizarse'],
    [{ ...OK, server: 'unknown' }, 'server-unknown', 'conexión'],
    [OK, 'ok', 'aviso de prueba'],
  ])('%j → %s', (diagnosis, code, text) => {
    const problem = pushProblem(diagnosis, true)
    expect(problem.code).toBe(code)
    expect(problem.text).toContain(text)
  })

  it('a subscribed device the server no longer has', () => {
    expect(pushProblem(OK, false).code).toBe('not-registered')
    expect(pushProblem(OK, null).code).toBe('ok')
  })

  it('says the first broken link: installing comes before the permission', () => {
    expect(pushProblem({ ...OK, ios: true, installed: false, permission: 'denied' }).code).toBe('install')
  })
})

import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  currentSubscription,
  deviceLabel,
  disablePush,
  dropLocalSubscription,
  enablePush,
  getPushSupport,
  isSafeAppPath,
  PUSH_DEVICE_ID_KEY,
  pushWorkerState,
  PushWorkerError,
  removePushDevice,
  renewPushDevice,
  renewPushDeviceWithRetry,
  thisPushDeviceId,
  unregisterThisDevice,
  urlBase64ToBytes,
} from './webPush.js'
import * as service from './push.service.js'
import { whenReloadAllowed } from '../pwa/reloadGate.js'

vi.mock('./push.service.js', () => ({
  getWebPushConfigRequest: vi.fn(),
  registerPushDeviceRequest: vi.fn(),
  removePushDeviceRequest: vi.fn(),
  unregisterPushDeviceRequest: vi.fn(),
}))

const ANDROID = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0 Mobile Safari/537.36'
const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1'

// 65 bytes of an uncompressed P-256 point, base64url
const KEY = 'BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA_0QTpQtUbVlUls0VJXg7A8u-Ts1XbjhazAkj7I99e8QcYP7DkM'

function fakeSubscription(endpoint = 'https://fcm.googleapis.com/fcm/send/abc', key = KEY) {
  return {
    endpoint,
    options: { applicationServerKey: urlBase64ToBytes(key).buffer },
    toJSON: () => ({ endpoint, keys: { p256dh: 'p256dh-key', auth: 'auth-key' } }),
    unsubscribe: vi.fn().mockResolvedValue(true),
  }
}

/**
 * A service worker. `answers`: it has push-sw.js with the ping (T49c2); a worker built before T42c never answers.
 * `setState` moves it and fires `statechange`.
 */
function fakeWorker({ answers = true, state = 'activated' } = {}) {
  const listeners = new Set()
  const worker = {
    state,
    postMessage: vi.fn((message, ports) => {
      if (message?.type === 'asaltamontes:push-sw-ping' && answers) ports[0].postMessage({ type: message.type, version: 1 })
      if (message?.type === 'SKIP_WAITING') worker.onSkipWaiting?.()
    }),
    addEventListener: (_type, fn) => listeners.add(fn),
    removeEventListener: (_type, fn) => listeners.delete(fn),
    setState(next) {
      worker.state = next
      listeners.forEach((fn) => fn())
    },
  }
  return worker
}

/** A browser with push: `subscription` is what it already has; `active` and `waiting` its service workers. */
function fakeWindow({
  userAgent = ANDROID,
  permission = 'default',
  subscription = null,
  standalone = false,
  requestResult = 'granted',
  active = fakeWorker(),
  waiting = null,
} = {}) {
  const pushManager = {
    getSubscription: vi.fn().mockImplementation(async () => subscription),
    subscribe: vi.fn().mockImplementation(async () => fakeSubscription()),
  }
  const registration = { pushManager, active, waiting, installing: null, update: vi.fn().mockResolvedValue(undefined) }
  const win = {
    navigator: {
      userAgent,
      standalone,
      serviceWorker: { getRegistration: vi.fn().mockResolvedValue(registration), ready: Promise.resolve(registration) },
    },
    PushManager: function PushManager() {},
    Notification: { permission, requestPermission: vi.fn().mockResolvedValue(requestResult) },
    matchMedia: () => ({ matches: standalone }),
  }
  return { win, pushManager }
}

beforeEach(() => {
  localStorage.clear()
  service.removePushDeviceRequest.mockResolvedValue(undefined)
  service.registerPushDeviceRequest.mockResolvedValue({})
  service.unregisterPushDeviceRequest.mockResolvedValue(undefined)
})

describe('getPushSupport', () => {
  it('tells default, granted and denied apart', () => {
    expect(getPushSupport(fakeWindow({ permission: 'default' }).win)).toBe('default')
    expect(getPushSupport(fakeWindow({ permission: 'granted' }).win)).toBe('granted')
    expect(getPushSupport(fakeWindow({ permission: 'denied' }).win)).toBe('denied')
  })

  it('is unsupported without service worker, PushManager or Notification', () => {
    const noWorker = fakeWindow().win
    delete noWorker.navigator.serviceWorker
    expect(getPushSupport(noWorker)).toBe('unsupported')
    const noManager = fakeWindow().win
    delete noManager.PushManager
    expect(getPushSupport(noManager)).toBe('unsupported')
    const noNotification = fakeWindow().win
    delete noNotification.Notification
    expect(getPushSupport(noNotification)).toBe('unsupported')
  })

  it('asks iPhone users to install the app first, whatever the browser claims to support', () => {
    expect(getPushSupport(fakeWindow({ userAgent: IPHONE }).win)).toBe('ios-install')
    // Safari in a tab has no PushManager at all: still "install", not "unsupported"
    const tab = fakeWindow({ userAgent: IPHONE }).win
    delete tab.PushManager
    expect(getPushSupport(tab)).toBe('ios-install')
  })

  it('lets an installed iPhone app ask for the permission', () => {
    expect(getPushSupport(fakeWindow({ userAgent: IPHONE, standalone: true }).win)).toBe('default')
  })
})

describe('isSafeAppPath', () => {
  it.each(['/home', '/messages?conversation=0190a5c0-0000-7000-8000-000000000001', '/events/3#chat', '/'])('accepts %s', (url) => {
    expect(isSafeAppPath(url, 'https://app.test')).toBe(true)
  })

  it.each([
    '//evil.example/x', '/\\evil.example', 'https://evil.example', 'javascript:alert(1)', 'home', '', null, undefined, 42,
    '/api/push/devices', '/auth/refresh', '/media/avatar/a.jpg', '/ws-asaltamontes/info', '/actuator/health',
    '/home\nSet-Cookie: x',
  ])('rejects %s', (url) => {
    expect(isSafeAppPath(url, 'https://app.test')).toBe(false)
  })
})

describe('deviceLabel', () => {
  it('names the browser and the system', () => {
    expect(deviceLabel(ANDROID)).toBe('Chrome en Android')
    expect(deviceLabel(IPHONE)).toBe('Safari en iPhone')
    expect(deviceLabel('Mozilla/5.0 (X11; Linux x86_64; rv:125.0) Gecko/20100101 Firefox/125.0')).toBe('Firefox en Linux')
    expect(deviceLabel('')).toBe('Navegador')
  })
})

describe('enablePush', () => {
  it('asks the permission first, then subscribes with the server key and registers the device', async () => {
    const { win, pushManager } = fakeWindow()

    await expect(enablePush(KEY, win)).resolves.toBe('on')

    expect(win.Notification.requestPermission).toHaveBeenCalledTimes(1)
    expect(win.Notification.requestPermission.mock.invocationCallOrder[0]).toBeLessThan(pushManager.subscribe.mock.invocationCallOrder[0])
    const options = pushManager.subscribe.mock.calls[0][0]
    expect(options.userVisibleOnly).toBe(true)
    expect(Array.from(options.applicationServerKey)).toEqual(Array.from(urlBase64ToBytes(KEY)))
    expect(service.registerPushDeviceRequest).toHaveBeenCalledWith({
      endpoint: 'https://fcm.googleapis.com/fcm/send/abc',
      p256dh: 'p256dh-key',
      auth: 'auth-key',
      label: 'Chrome en Android',
    })
  })

  it('does nothing else when she denies the permission', async () => {
    const { win, pushManager } = fakeWindow({ requestResult: 'denied' })

    await expect(enablePush(KEY, win)).resolves.toBe('denied')

    expect(pushManager.subscribe).not.toHaveBeenCalled()
    expect(service.registerPushDeviceRequest).not.toHaveBeenCalled()
  })

  it('does nothing when she closes the prompt without answering', async () => {
    const { win, pushManager } = fakeWindow({ requestResult: 'default' })

    await expect(enablePush(KEY, win)).resolves.toBe('dismissed')

    expect(pushManager.subscribe).not.toHaveBeenCalled()
  })

  it('reuses a subscription made with the same key', async () => {
    const existing = fakeSubscription()
    const { win, pushManager } = fakeWindow({ subscription: existing })

    await enablePush(KEY, win)

    expect(pushManager.subscribe).not.toHaveBeenCalled()
    expect(existing.unsubscribe).not.toHaveBeenCalled()
    expect(service.registerPushDeviceRequest).toHaveBeenCalledTimes(1)
  })

  it('replaces a subscription made with another key', async () => {
    const otherKey = 'BEl62iUYgUivxIkv69yViEuiBIa-Ib9-SkvMeAtA3LFgDzkrxZJjSgSnfckjBJuBkr3qBUYIHBQFLXYp5Nksh8U'
    const old = fakeSubscription('https://fcm.googleapis.com/fcm/send/old', otherKey)
    const { win, pushManager } = fakeWindow({ subscription: old })

    await enablePush(KEY, win)

    expect(old.unsubscribe).toHaveBeenCalled()
    expect(pushManager.subscribe).toHaveBeenCalledTimes(1)
  })
})

describe('the worker that receives the pushes (T49c2)', () => {
  it('tells ok, waiting, outdated and none apart', async () => {
    expect(await pushWorkerState(fakeWindow().win.navigator)).toBe('ok')
    expect(await pushWorkerState(fakeWindow({ active: fakeWorker({ answers: false }), waiting: fakeWorker({ state: 'installed' }) }).win.navigator)).toBe('waiting')
    expect(await pushWorkerState(fakeWindow({ active: fakeWorker({ answers: false }) }).win.navigator)).toBe('outdated')
    expect(await pushWorkerState(fakeWindow({ active: null }).win.navigator)).toBe('none')
    expect(await pushWorkerState({})).toBe('none')
  })

  it('activates the worker in waiting before subscribing when the active one cannot show a push', async () => {
    const waiting = fakeWorker({ state: 'installed' })
    const { win, pushManager } = fakeWindow({ active: fakeWorker({ answers: false }), waiting })
    const registration = await win.navigator.serviceWorker.getRegistration()
    waiting.onSkipWaiting = () => {
      registration.active = waiting
      registration.waiting = null
      waiting.setState('activated')
    }

    await expect(enablePush(KEY, win)).resolves.toBe('on')

    expect(waiting.postMessage).toHaveBeenCalledWith({ type: 'SKIP_WAITING' })
    expect(pushManager.subscribe).toHaveBeenCalledTimes(1)
    const skipped = waiting.postMessage.mock.invocationCallOrder[waiting.postMessage.mock.calls.findIndex(([m]) => m.type === 'SKIP_WAITING')]
    expect(skipped).toBeLessThan(pushManager.subscribe.mock.invocationCallOrder[0])
  })

  it('never subscribes when no worker can show a push', async () => {
    const { win, pushManager } = fakeWindow({ active: fakeWorker({ answers: false }) })

    await expect(enablePush(KEY, win)).rejects.toBeInstanceOf(PushWorkerError)

    expect(pushManager.subscribe).not.toHaveBeenCalled()
    expect(service.registerPushDeviceRequest).not.toHaveBeenCalled()
  })

  it('holds the reload of the new worker until the device is registered', async () => {
    let finishRegister
    service.registerPushDeviceRequest.mockReturnValue(new Promise((resolve) => { finishRegister = resolve }))
    const { win } = fakeWindow()
    const reloaded = vi.fn()

    const enabling = enablePush(KEY, win)
    await vi.waitFor(() => expect(service.registerPushDeviceRequest).toHaveBeenCalled())
    whenReloadAllowed().then(reloaded)
    await Promise.resolve()
    expect(reloaded).not.toHaveBeenCalled()

    finishRegister({})
    await enabling
    await vi.waitFor(() => expect(reloaded).toHaveBeenCalled())
  })

  it('renewing never waits for a ping: the subscription already exists', async () => {
    service.getWebPushConfigRequest.mockResolvedValue({ enabled: true, publicKey: KEY })
    const active = fakeWorker({ answers: false })
    const { win } = fakeWindow({ permission: 'granted', subscription: fakeSubscription(), active })

    await expect(renewPushDevice(win)).resolves.toBe(true)

    expect(active.postMessage).not.toHaveBeenCalled()
  })

  it('registers a replaced subscription again, retrying while the network comes back', async () => {
    service.getWebPushConfigRequest
      .mockRejectedValueOnce(new Error('offline'))
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue({ enabled: true, publicKey: KEY })
    const { win } = fakeWindow({ permission: 'granted', subscription: fakeSubscription() })

    await expect(renewPushDeviceWithRetry(win, [0, 0])).resolves.toBe(true)
    expect(service.registerPushDeviceRequest).toHaveBeenCalledTimes(1)

    service.getWebPushConfigRequest.mockRejectedValue(new Error('offline'))
    await expect(renewPushDeviceWithRetry(win, [0])).rejects.toThrow('offline')
  })
})

describe('renewPushDevice', () => {
  it('never subscribes when the subscription went away meanwhile (a logout crossed it)', async () => {
    service.getWebPushConfigRequest.mockResolvedValue({ enabled: true, publicKey: KEY })
    const { win, pushManager } = fakeWindow({ permission: 'granted', subscription: fakeSubscription() })
    // currentSubscription sees it; by the time it renews, the logout has removed it
    pushManager.getSubscription.mockResolvedValueOnce(fakeSubscription()).mockResolvedValue(null)

    await expect(renewPushDevice(win)).resolves.toBe(false)

    expect(pushManager.subscribe).not.toHaveBeenCalled()
    expect(service.registerPushDeviceRequest).not.toHaveBeenCalled()
  })

  it('stops retrying once she has logged out', async () => {
    service.getWebPushConfigRequest.mockRejectedValue(new Error('offline'))
    let signedIn = true
    const { win } = fakeWindow({ permission: 'granted', subscription: fakeSubscription() })
    service.getWebPushConfigRequest.mockImplementationOnce(async () => {
      signedIn = false
      throw new Error('offline')
    })

    await expect(renewPushDeviceWithRetry(win, [0, 0], { stillSignedIn: () => signedIn })).resolves.toBe(false)
    expect(service.getWebPushConfigRequest).toHaveBeenCalledTimes(1)
  })

  it('registers again a device that already has a subscription', async () => {
    service.getWebPushConfigRequest.mockResolvedValue({ enabled: true, publicKey: KEY })
    const { win } = fakeWindow({ permission: 'granted', subscription: fakeSubscription() })

    await expect(renewPushDevice(win)).resolves.toBe(true)

    expect(service.registerPushDeviceRequest).toHaveBeenCalledTimes(1)
  })

  it('never subscribes by itself: a granted permission without subscription (after a logout) stays as it is', async () => {
    const { win, pushManager } = fakeWindow({ permission: 'granted', subscription: null })

    await expect(renewPushDevice(win)).resolves.toBe(false)

    expect(pushManager.subscribe).not.toHaveBeenCalled()
    expect(service.registerPushDeviceRequest).not.toHaveBeenCalled()
  })

  it('does nothing without the permission or when the server has no push', async () => {
    const asking = fakeWindow({ permission: 'default', subscription: fakeSubscription() })
    await expect(renewPushDevice(asking.win)).resolves.toBe(false)

    service.getWebPushConfigRequest.mockResolvedValue({ enabled: false, publicKey: null })
    const off = fakeWindow({ permission: 'granted', subscription: fakeSubscription() })
    await expect(renewPushDevice(off.win)).resolves.toBe(false)
    expect(service.registerPushDeviceRequest).not.toHaveBeenCalled()
  })
})

describe('leaving', () => {
  it('unregisters the device from the server and then from the browser', async () => {
    const subscription = fakeSubscription()
    const { win } = fakeWindow({ subscription })

    await unregisterThisDevice(win.navigator)

    expect(service.unregisterPushDeviceRequest).toHaveBeenCalledWith(subscription.endpoint)
    expect(subscription.unsubscribe).toHaveBeenCalled()
    expect(service.unregisterPushDeviceRequest.mock.invocationCallOrder[0]).toBeLessThan(subscription.unsubscribe.mock.invocationCallOrder[0])
  })

  it('still leaves the browser, and does not throw, when the server cannot be reached', async () => {
    service.unregisterPushDeviceRequest.mockRejectedValue(new Error('offline'))
    const subscription = fakeSubscription()
    const { win } = fakeWindow({ subscription })

    await expect(unregisterThisDevice(win.navigator)).resolves.toBeUndefined()

    expect(subscription.unsubscribe).toHaveBeenCalled()
  })

  it('does nothing without a subscription or without service worker support', async () => {
    await unregisterThisDevice(fakeWindow().win.navigator)
    await unregisterThisDevice({})
    expect(service.unregisterPushDeviceRequest).not.toHaveBeenCalled()
    await expect(currentSubscription({})).resolves.toBeNull()
  })

  it('closes the notices still in the tray so the next person does not read them', async () => {
    const notice = { close: vi.fn() }
    const { win } = fakeWindow({ subscription: fakeSubscription() })
    const registration = await win.navigator.serviceWorker.getRegistration()
    registration.getNotifications = vi.fn().mockResolvedValue([notice])

    await unregisterThisDevice(win.navigator)

    expect(notice.close).toHaveBeenCalled()
  })

  it('drops the local subscription without calling the server (the session is already gone)', async () => {
    const subscription = fakeSubscription()
    const { win } = fakeWindow({ subscription })

    await dropLocalSubscription(win.navigator)

    expect(subscription.unsubscribe).toHaveBeenCalled()
    expect(service.unregisterPushDeviceRequest).not.toHaveBeenCalled()
  })

  describe('Ajustes (T42d)', () => {
    it('remembers the id the server gave this browser, and forgets it when it leaves', async () => {
      service.registerPushDeviceRequest.mockResolvedValue({ publicId: 'dev-1' })
      const { win } = fakeWindow({ permission: 'default' })

      await enablePush(KEY, win)
      expect(thisPushDeviceId()).toBe('dev-1')

      await dropLocalSubscription(win.navigator)
      expect(thisPushDeviceId()).toBeNull()
      expect(localStorage.getItem(PUSH_DEVICE_ID_KEY)).toBeNull()
    })

    it('disabling asks the server first, then leaves the browser; if the server fails nothing changes', async () => {
      const subscription = fakeSubscription()
      const { win } = fakeWindow({ subscription })
      localStorage.setItem(PUSH_DEVICE_ID_KEY, JSON.stringify('dev-1'))

      service.unregisterPushDeviceRequest.mockRejectedValueOnce(new Error('offline'))
      await expect(disablePush(win.navigator)).rejects.toThrow('offline')
      expect(subscription.unsubscribe).not.toHaveBeenCalled()
      expect(thisPushDeviceId()).toBe('dev-1')

      await disablePush(win.navigator)
      expect(service.unregisterPushDeviceRequest).toHaveBeenLastCalledWith(subscription.endpoint)
      expect(subscription.unsubscribe).toHaveBeenCalled()
      expect(thisPushDeviceId()).toBeNull()
    })

    it('removing another device only asks the server; removing this one also drops the subscription', async () => {
      const subscription = fakeSubscription()
      const { win } = fakeWindow({ subscription })
      localStorage.setItem(PUSH_DEVICE_ID_KEY, JSON.stringify('mine'))

      await removePushDevice('other', win.navigator)
      expect(service.removePushDeviceRequest).toHaveBeenCalledWith('other')
      expect(subscription.unsubscribe).not.toHaveBeenCalled()

      await removePushDevice('mine', win.navigator)
      expect(service.removePushDeviceRequest).toHaveBeenCalledWith('mine')
      expect(subscription.unsubscribe).toHaveBeenCalled()
      expect(thisPushDeviceId()).toBeNull()
    })

    it('if removing fails on the server, this browser keeps its subscription', async () => {
      const subscription = fakeSubscription()
      const { win } = fakeWindow({ subscription })
      localStorage.setItem(PUSH_DEVICE_ID_KEY, JSON.stringify('mine'))
      service.removePushDeviceRequest.mockRejectedValue(new Error('500'))

      await expect(removePushDevice('mine', win.navigator)).rejects.toThrow('500')

      expect(subscription.unsubscribe).not.toHaveBeenCalled()
      expect(thisPushDeviceId()).toBe('mine')
    })
  })
})

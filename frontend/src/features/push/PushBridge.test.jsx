import { act, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import PushBridge from './PushBridge'
import * as webPush from './webPush.js'

const auth = { isAuthenticated: true }
vi.mock('../auth/hooks/useAuth', () => ({ useAuth: () => auth }))
vi.mock('./webPush.js', async (importOriginal) => ({
  ...(await importOriginal()),
  renewPushDevice: vi.fn(),
  renewPushDeviceWithRetry: vi.fn(),
}))

let worker

function Where() {
  const location = useLocation()
  return <p data-testid="where">{location.pathname + location.search}</p>
}

function renderBridge() {
  render(
    <MemoryRouter initialEntries={['/home']}>
      <PushBridge />
      <Routes><Route path="*" element={<Where />} /></Routes>
    </MemoryRouter>,
  )
}

const post = (data) => act(() => { worker.dispatchEvent(new MessageEvent('message', { data })) })

beforeEach(() => {
  auth.isAuthenticated = true
  webPush.renewPushDevice.mockResolvedValue(true)
  webPush.renewPushDeviceWithRetry.mockResolvedValue(true)
  worker = new EventTarget()
  Object.defineProperty(navigator, 'serviceWorker', { value: worker, configurable: true })
})

afterEach(() => {
  delete navigator.serviceWorker
})

describe('PushBridge', () => {
  it('goes to the route of a tapped notification', () => {
    renderBridge()

    post({ type: 'asaltamontes:navigate', url: '/messages?conversation=abc' })

    expect(screen.getByTestId('where')).toHaveTextContent('/messages?conversation=abc')
  })

  it.each([
    { type: 'asaltamontes:navigate', url: 'https://evil.example/x' },
    { type: 'asaltamontes:navigate', url: '//evil.example' },
    { type: 'asaltamontes:navigate', url: '/api/users/me' },
    { type: 'other', url: '/messages' },
    null,
  ])('ignores %j', (data) => {
    renderBridge()

    post(data)

    expect(screen.getByTestId('where')).toHaveTextContent('/home')
  })

  it('stops listening when it unmounts', () => {
    const remove = vi.spyOn(worker, 'removeEventListener')
    const { unmount } = render(<MemoryRouter><PushBridge /></MemoryRouter>)

    unmount()

    expect(remove).toHaveBeenCalledWith('message', expect.any(Function))
  })

  it('renews the device subscription at startup with a session, and not without one', () => {
    renderBridge()
    expect(webPush.renewPushDevice).toHaveBeenCalledTimes(1)

    webPush.renewPushDevice.mockClear()
    auth.isAuthenticated = false
    renderBridge()
    expect(webPush.renewPushDevice).not.toHaveBeenCalled()
  })

  it('does not break the app where there is no service worker', () => {
    delete navigator.serviceWorker

    expect(() => renderBridge()).not.toThrow()
  })

  it('registers the new subscription when the service worker says the browser replaced it (T49c2)', () => {
    renderBridge()

    post({ type: 'asaltamontes:subscription-changed' })

    expect(webPush.renewPushDeviceWithRetry).toHaveBeenCalledTimes(1)
  })

  it('without a session, a replaced subscription is left for the next login', () => {
    auth.isAuthenticated = false
    renderBridge()

    post({ type: 'asaltamontes:subscription-changed' })

    expect(webPush.renewPushDeviceWithRetry).not.toHaveBeenCalled()
  })
})

import { describe, expect, it, vi } from 'vitest'
import { consumePushAction } from './pushActions.js'

function navWith(answer) {
  const worker = {
    postMessage: vi.fn((message, [port]) => {
      if (answer !== undefined) port.postMessage({ type: 'asaltamontes:push-action', used: answer(message.path) })
    }),
  }
  return { nav: { serviceWorker: { ready: Promise.resolve({ active: worker }) } }, worker }
}

describe('consumePushAction (T80c)', () => {
  it('asks the worker whether the route was opened by a button', async () => {
    const { nav, worker } = navWith((path) => path === '/events/e1?week=skip')
    await expect(consumePushAction('/events/e1?week=skip', nav)).resolves.toBe(true)
    await expect(consumePushAction('/events/e2?week=skip', nav)).resolves.toBe(false)
    expect(worker.postMessage.mock.calls[0][0]).toEqual({ type: 'asaltamontes:push-action', path: '/events/e1?week=skip' })
  })

  it('is no without a service worker', async () => {
    await expect(consumePushAction('/events/e1?week=skip', {})).resolves.toBe(false)
  })
})

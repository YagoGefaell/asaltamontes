import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

// Fake stompjs Client (as in useWebSocket.reconnect.test.js): keeps the config and what is published
const clients = []
vi.mock('@stomp/stompjs', () => ({
  Client: class {
    constructor(config) {
      Object.assign(this, config)
      this.config = config
      this.connected = false
      this.activations = 0
      this.deactivations = 0
      this.published = []
      clients.push(this)
    }
    activate() {
      this.activations += 1
      this.config.beforeConnect(this)
    }
    async deactivate() {
      this.deactivations += 1
      this.connected = false
    }
    publish(frame) {
      this.published.push({ destination: frame.destination, body: JSON.parse(frame.body) })
    }
    serverAccepts() {
      this.connected = true
      this.config.onConnect({})
    }
    socketCloses() {
      this.connected = false
      this.config.onWebSocketClose({ code: 1000, reason: '' })
    }
  },
}))

vi.mock('../../../lib/api-client.js', () => ({
  apiClient: { refreshSession: vi.fn(), expireSession: vi.fn() },
}))

const { useWebSocket, HEARTBEAT_MS, HIDDEN_CLOSE_MS } = await import('./useWebSocket.js')
const { setPresenceChat } = await import('../utils/presence.js')
const { setAccessToken, clearAccessToken } = await import('../../auth/services/auth-token.js')

const flush = () => act(async () => { await Promise.resolve(); await Promise.resolve() })

function setVisibility(state) {
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => state })
  document.dispatchEvent(new Event('visibilitychange'))
}

const presenceOf = (client) => client.published.filter((p) => p.destination === '/app/presence').map((p) => p.body)

describe('useWebSocket presence and heartbeats (T49a, BUG-143, D-046)', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    vi.spyOn(console, 'log').mockImplementation(() => {})
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    clients.length = 0
    const payload = btoa(JSON.stringify({ exp: Math.floor(Date.now() / 1000) + 600 }))
    setAccessToken(`h.${payload}.s`)
    setPresenceChat(null)
    setVisibility('visible')
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
    clearAccessToken()
  })

  async function connected() {
    const hook = renderHook(() => useWebSocket(true))
    await flush()
    const client = clients[0]
    act(() => client.serverAccepts())
    return { client, ...hook }
  }

  it('asks the server for 10 s heartbeats', async () => {
    const { client } = await connected()
    expect(client.heartbeatIncoming).toBe(HEARTBEAT_MS)
    expect(client.heartbeatOutgoing).toBe(HEARTBEAT_MS)
    expect(HEARTBEAT_MS).toBe(10000)
  })

  it('reports visible on connecting, and hidden when the page is hidden or left', async () => {
    const { client } = await connected()
    expect(presenceOf(client)).toEqual([{ visible: true }])

    act(() => setVisibility('hidden'))
    expect(presenceOf(client).at(-1)).toEqual({ visible: false })

    act(() => setVisibility('visible'))
    expect(presenceOf(client).at(-1)).toEqual({ visible: true })

    act(() => { window.dispatchEvent(new Event('pagehide')) })
    expect(presenceOf(client).at(-1)).toEqual({ visible: false })
  })

  it('reports the open chat while visible, and none once hidden', async () => {
    const { client } = await connected()

    act(() => setPresenceChat('0192f3a0-aaaa-7000-8000-000000000001'))
    expect(presenceOf(client).at(-1)).toEqual({ visible: true, conversationId: '0192f3a0-aaaa-7000-8000-000000000001' })

    act(() => setVisibility('hidden'))
    expect(presenceOf(client).at(-1)).toEqual({ visible: false })

    act(() => setVisibility('visible'))
    act(() => setPresenceChat(null))
    expect(presenceOf(client).at(-1)).toEqual({ visible: true })
  })

  it('closes the socket after a while hidden, does not reconnect, and reopens when it is visible again', async () => {
    const { client } = await connected()

    act(() => setVisibility('hidden'))
    await act(async () => { vi.advanceTimersByTime(HIDDEN_CLOSE_MS - 1000) })
    expect(client.deactivations).toBe(0)

    await act(async () => { vi.advanceTimersByTime(1500) })
    expect(client.deactivations).toBe(1)
    act(() => client.socketCloses())
    await act(async () => { vi.advanceTimersByTime(120000) })
    expect(client.activations).toBe(1) // hidden: nobody reconnects it

    await act(async () => { setVisibility('visible') })
    await flush()
    expect(client.activations).toBe(2)
    act(() => client.serverAccepts())
    expect(presenceOf(client).at(-1)).toEqual({ visible: true })
  })

  it('does not close the socket when she comes back before the delay', async () => {
    const { client } = await connected()

    act(() => setVisibility('hidden'))
    await act(async () => { vi.advanceTimersByTime(HIDDEN_CLOSE_MS - 5000) })
    act(() => setVisibility('visible'))
    await act(async () => { vi.advanceTimersByTime(HIDDEN_CLOSE_MS * 2) })

    expect(client.deactivations).toBe(0)
  })
})

import { act, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import InAppMessageBanner, { BANNER_MS } from './InAppMessageBanner'
import { dismissMessageBanner, showMessageBanner } from '../utils/messageBanner'

function Where() {
  const location = useLocation()
  return <p data-testid="where">{location.pathname}{location.search}</p>
}

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <InAppMessageBanner />
      <Routes><Route path="*" element={<Where />} /></Routes>
    </MemoryRouter>,
  )
}

const banner = { conversationId: 'c1', title: 'Bea', name: 'Bea', text: 'salimos a las 8', avatarUrl: null }

describe('InAppMessageBanner (T55b)', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => {
    act(() => dismissMessageBanner())
    vi.useRealTimers()
  })

  it('a tap opens the chat and the banner goes', () => {
    renderAt('/home')
    act(() => showMessageBanner(banner))
    fireEvent.click(screen.getByRole('button', { name: /Mensaje de Bea: salimos a las 8/ }))
    expect(screen.getByTestId('where')).toHaveTextContent('/messages?conversation=c1')
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('goes by itself after a few seconds', () => {
    renderAt('/home')
    act(() => showMessageBanner(banner))
    expect(screen.getByRole('status')).toBeInTheDocument()
    act(() => vi.advanceTimersByTime(BANNER_MS))
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('goes when swiped up', () => {
    renderAt('/home')
    act(() => showMessageBanner(banner))
    const button = screen.getByRole('button', { name: /Mensaje de Bea/ })
    fireEvent.touchStart(button, { touches: [{ clientY: 100 }] })
    fireEvent.touchEnd(button, { changedTouches: [{ clientY: 40 }] })
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('does not show on the chat list, which already shows the message', () => {
    renderAt('/messages')
    act(() => showMessageBanner(banner))
    expect(screen.queryByRole('status')).toBeNull()
  })
})

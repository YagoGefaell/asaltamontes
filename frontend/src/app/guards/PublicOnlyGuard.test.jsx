import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ isAuthenticated: true, checkingAuth: false }) }))

import PublicOnlyGuard from './PublicOnlyGuard.jsx'

const ID = '01a18240-696f-77af-af2f-ba9d6b6e5e6b'

function renderWith(from) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: '/login', state: from ? { from } : undefined }]}>
      <Routes>
        <Route element={<PublicOnlyGuard />}><Route path="/login" element={<p>login</p>} /></Route>
        <Route path="/home" element={<p>inicio</p>} />
        <Route path="/events/:id" element={<p>la quedada</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('PublicOnlyGuard (T60b)', () => {
  it('goes back to the event she came from after logging in', () => {
    renderWith(`/events/${ID}`)
    expect(screen.getByText('la quedada')).toBeInTheDocument()
  })

  it('never to another address: home', () => {
    renderWith('https://otra.web/robar')
    expect(screen.getByText('inicio')).toBeInTheDocument()
  })

  it('home by default', () => {
    renderWith(null)
    expect(screen.getByText('inicio')).toBeInTheDocument()
  })

  it('an invitation link opened with a session goes home (T98)', () => {
    render(
      <MemoryRouter initialEntries={['/register?invite=K7MQ2XW9TH']}>
        <Routes>
          <Route element={<PublicOnlyGuard />}><Route path="/register" element={<p>registro</p>} /></Route>
          <Route path="/home" element={<p>inicio</p>} />
        </Routes>
      </MemoryRouter>,
    )
    expect(screen.getByText('inicio')).toBeInTheDocument()
  })
})

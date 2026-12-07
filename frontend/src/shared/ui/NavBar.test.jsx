import fs from 'node:fs'
import path from 'node:path'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const session = { currentUser: null }
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => session }))
vi.mock('../../features/events/services/events.service.js', () => ({ getMyLastEventRequest: vi.fn() }))

import { getMyLastEventRequest } from '../../features/events/services/events.service.js'
import Navbar from './NavBar.jsx'

beforeEach(() => {
  vi.clearAllMocks()
  session.currentUser = null
})

function renderBar(path = '/home') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Navbar />
    </MemoryRouter>,
  )
}

describe('NavBar', () => {
  it('has Inicio · Quedadas · + · Comunidades · Perfil, only icons with accessible names (T63, D-053.1)', () => {
    renderBar()
    const items = [...document.querySelectorAll('.bottom-nav > a, .bottom-nav > button')]
    expect(items.map((i) => i.getAttribute('aria-label'))).toEqual(['Inicio', 'Quedadas', 'Crear', 'Comunidades', 'Perfil'])
    expect(screen.getAllByRole('link').map((l) => l.getAttribute('href'))).toEqual(['/home', '/events', '/communities', '/me'])
    expect(document.querySelector('.bottom-nav').textContent).toBe('')
  })

  it('«+» opens the sheet with the event first: two taps to create one from any screen (Q-1, UX-9)', () => {
    renderBar()
    fireEvent.click(screen.getByRole('button', { name: 'Crear' }))
    const sheet = screen.getByRole('dialog', { name: 'Crear' })
    const options = within(sheet).getAllByRole('link')
    expect(options.map((o) => o.getAttribute('href'))).toEqual(['/events/new', '/posts/new'])
    expect(options[0]).toHaveTextContent('Quedada')
    expect(options[0]).toHaveTextContent('Organiza una salida y que se apunten')
    expect(options[1]).toHaveTextContent('Publicación')
  })

  it('«Repetir la última» comes right after Quedada, with the title of her last event (T64b)', async () => {
    session.currentUser = { username: 'ana' }
    getMyLastEventRequest.mockResolvedValue({ id: 'e-7', title: 'Escaleras + trote 25 min' })
    renderBar()
    fireEvent.click(screen.getByRole('button', { name: 'Crear' }))
    const sheet = screen.getByRole('dialog', { name: 'Crear' })
    expect(await within(sheet).findByRole('link', { name: /Repetir la última/ })).toHaveTextContent('Escaleras + trote 25 min')
    expect(getMyLastEventRequest).toHaveBeenCalledWith('ana')
    expect(within(sheet).getAllByRole('link').map((o) => o.getAttribute('href'))).toEqual(['/events/new', '/events/new?repeat=e-7', '/posts/new'])
  })

  it('without a last event there is nothing to repeat (T64b)', async () => {
    session.currentUser = { username: 'ana' }
    getMyLastEventRequest.mockResolvedValue(null)
    renderBar()
    fireEvent.click(screen.getByRole('button', { name: 'Crear' }))
    await waitFor(() => expect(getMyLastEventRequest).toHaveBeenCalled())
    expect(screen.queryByRole('link', { name: /Repetir la última/ })).toBeNull()
  })

  it('no longer holds notifications or messages', () => {
    renderBar()
    expect(screen.queryByRole('link', { name: /Notificaciones/ })).toBeNull()
    expect(screen.queryByRole('link', { name: /Mensajes/ })).toBeNull()
  })

  it('marks the current section with aria-current', () => {
    renderBar('/communities/mi-club')
    expect(screen.getByRole('link', { name: 'Comunidades' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: 'Inicio' })).not.toHaveAttribute('aria-current')
  })

  it('highlights Inicio from the first screen: / goes to /home (T29ao)', async () => {
    render(
      <MemoryRouter initialEntries={['/']}>
        <Routes>
          <Route path="/" element={<><Outlet /><Navbar /></>}>
            <Route index element={<Navigate to="/home" replace />} />
            <Route path="home" element={<p>inicio</p>} />
          </Route>
        </Routes>
      </MemoryRouter>,
    )
    expect(await screen.findByRole('link', { name: 'Inicio' })).toHaveAttribute('aria-current', 'page')
  })

  it('the app redirects / to /home (T29ao)', () => {
    const router = fs.readFileSync(path.join(import.meta.dirname, '../../app/router.jsx'), 'utf8')
    expect(router).toMatch(/<Route index element={<Navigate to="\/home" replace \/>} \/>/)
  })

  it('the bar and the room left for it come from the same token, with some margin (T29ao)', () => {
    const nav = fs.readFileSync(path.join(import.meta.dirname, 'NavBar.css'), 'utf8')
    const layout = fs.readFileSync(path.join(import.meta.dirname, '../layouts/MainLayout.css'), 'utf8')
    expect(nav).toMatch(/height:\s*var\(--bottom-nav-height\)/)
    expect(layout).toMatch(/padding-bottom:\s*calc\(var\(--bottom-nav-height\) \+ var\(--space-4\)\)/)
    // Only the colour of the active icon changes: no background
    expect(nav).not.toMatch(/\.active\s*{[^}]*background/)
  })
})

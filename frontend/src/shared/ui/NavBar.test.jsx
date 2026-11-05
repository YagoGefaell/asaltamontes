import fs from 'node:fs'
import path from 'node:path'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import Navbar from './NavBar.jsx'

function renderBar(path = '/home') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Navbar />
    </MemoryRouter>,
  )
}

describe('NavBar', () => {
  it('has exactly the 5 destinations, in order, with accessible names', () => {
    renderBar()
    const links = screen.getAllByRole('link')
    expect(links.map((l) => l.getAttribute('aria-label'))).toEqual([
      'Inicio', 'Buscar', 'Quedadas', 'Comunidades', 'Perfil',
    ])
    expect(links.map((l) => l.getAttribute('href'))).toEqual([
      '/home', '/search', '/events', '/communities', '/me',
    ])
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

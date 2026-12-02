import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import MainLayout from './MainLayout.jsx'
import { isFormRoute } from './formRoutes.js'

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/" element={<MainLayout />}>
          <Route path="*" element={<p>pantalla</p>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  )
}

describe('MainLayout (T29w)', () => {
  it.each(['/communities/new', '/posts/new', '/events/new', '/events/42/edit', '/report'])(
    'hides the bottom nav on the form %s',
    (path) => {
      renderAt(path)
      expect(screen.getByText('pantalla')).toBeInTheDocument()
      expect(screen.queryByRole('navigation', { name: 'Navegación principal' })).not.toBeInTheDocument()
    },
  )

  it.each(['/home', '/search', '/events', '/communities', '/communities/trail-vigo', '/me', '/users/ana', '/posts/7'])(
    'keeps the bottom nav on %s',
    (path) => {
      renderAt(path)
      expect(screen.getByRole('navigation', { name: 'Navegación principal' })).toBeInTheDocument()
    },
  )

  it('hides it on the event detail, whose action bar takes the bottom (T62b, #407)', () => {
    renderAt('/events/42')
    expect(screen.queryByRole('navigation', { name: 'Navegación principal' })).not.toBeInTheDocument()
  })

  it('does not take a community called "new" for a form only by prefix', () => {
    expect(isFormRoute('/communities/new-york')).toBe(false)
    expect(isFormRoute('/events/new/extra')).toBe(false)
  })
})

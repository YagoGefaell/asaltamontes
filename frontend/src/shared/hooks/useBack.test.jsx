import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useNavigate } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import SettingsLayout from '../layouts/SettingsLayout.jsx'
import useBack from './useBack.js'

function Back() {
  const goBack = useBack('/parent')
  return <button onClick={goBack}>atrás</button>
}

function Origin() {
  const navigate = useNavigate()
  return <button onClick={() => navigate('/detail')}>ir</button>
}

function renderApp(initial) {
  return render(
    <MemoryRouter initialEntries={initial}>
      <Routes>
        <Route path="/origin" element={<Origin />} />
        <Route path="/detail" element={<Back />} />
        <Route path="/parent" element={<p>padre</p>} />
        <Route path="/settings/security" element={<SettingsLayout title="Seguridad" backTo="/settings"><Back /></SettingsLayout>} />
        <Route path="/settings" element={<p>ajustes</p>} />
        <Route path="/community" element={<p>comunidades</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('useBack', () => {
  it('goes back to the screen she came from, not to the parent', () => {
    renderApp(['/origin'])
    fireEvent.click(screen.getByText('ir'))
    fireEvent.click(screen.getByText('atrás'))
    expect(screen.getByText('ir')).toBeTruthy()
    expect(screen.queryByText('padre')).toBeNull()
  })

  it('goes to the parent only when the screen was opened directly', () => {
    renderApp(['/detail'])
    fireEvent.click(screen.getByText('atrás'))
    expect(screen.getByText('padre')).toBeTruthy()
  })

  it('SettingsLayout arrow uses its backTo only without history', () => {
    renderApp(['/settings/security'])
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(screen.getByText('ajustes')).toBeTruthy()
  })

  it('SettingsLayout arrow returns to the origin when there is history', () => {
    renderApp(['/community', '/settings/security'])
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(screen.getByText('comunidades')).toBeTruthy()
  })
})

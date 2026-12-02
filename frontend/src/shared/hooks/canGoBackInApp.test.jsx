import { fireEvent, render, screen } from '@testing-library/react'
import { useEffect } from 'react'
import { BrowserRouter, Route, Routes, useNavigate } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { canGoBackInApp } from './canGoBackInApp.js'
import useBack from './useBack.js'

afterEach(() => window.history.replaceState(null, '', '/'))

describe('canGoBackInApp (T71)', () => {
  it('reads the position React Router keeps in history.state', () => {
    window.history.replaceState({ idx: 0, key: 'abc' }, '')
    expect(canGoBackInApp({ key: 'abc' })).toBe(false)
    window.history.replaceState({ idx: 2, key: 'def' }, '')
    expect(canGoBackInApp({ key: 'def' })).toBe(true)
  })

  it('without it (MemoryRouter), falls back to the default key', () => {
    window.history.replaceState(null, '')
    expect(canGoBackInApp({ key: 'default' })).toBe(false)
    expect(canGoBackInApp({ key: 'x1' })).toBe(true)
  })
})

// Like the start of the app: the first entry is replaced (session restored, a guard, the index route)
function Redirect() {
  const navigate = useNavigate()
  useEffect(() => navigate('/detail', { replace: true }), [navigate])
  return null
}

function Back() {
  const goBack = useBack('/parent')
  return <button onClick={goBack}>atrás</button>
}

function Origin() {
  const navigate = useNavigate()
  return <button onClick={() => navigate('/detail')}>ir</button>
}

function renderBrowser(path) {
  window.history.replaceState(null, '', path)
  return render(
    <BrowserRouter>
      <Routes>
        <Route path="/start" element={<Redirect />} />
        <Route path="/origin" element={<Origin />} />
        <Route path="/detail" element={<Back />} />
        <Route path="/parent" element={<p>padre</p>} />
      </Routes>
    </BrowserRouter>,
  )
}

describe('useBack in the real router (T71)', () => {
  it('opened from a notification and redirected with replace, goes to the parent instead of nowhere', async () => {
    renderBrowser('/start')
    fireEvent.click(await screen.findByText('atrás'))
    expect(await screen.findByText('padre')).toBeTruthy()
    expect(window.location.pathname).toBe('/parent')
  })

  it('with a screen of the app before, goes back to it', async () => {
    renderBrowser('/origin')
    fireEvent.click(screen.getByText('ir'))
    fireEvent.click(await screen.findByText('atrás'))
    expect(await screen.findByText('ir')).toBeTruthy()
  })
})

import fs from 'node:fs'
import path from 'node:path'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import LegalPage from './LegalPage.jsx'
import CookieNotice from '../../features/legal/CookieNotice.jsx'
import LegalLinks from '../../features/legal/LegalLinks.jsx'
import { LEGAL_DOCUMENTS, LEGAL_ORDER, TERMS_VERSION } from '../../features/legal/legalDocuments.js'
import { storage } from '../../utils/helpers.js'

const open = (url) => render(
  <MemoryRouter initialEntries={[url]}>
    <Routes>
      <Route path="/legal/:doc" element={<LegalPage />} />
    </Routes>
  </MemoryRouter>,
)

describe('Legal pages (T25c)', () => {
  it.each(LEGAL_ORDER)('%s loads without a session and carries the draft mark and the version', (slug) => {
    open(`/legal/${slug}`)
    expect(screen.getByRole('heading', { level: 1, name: LEGAL_DOCUMENTS[slug].title })).toBeInTheDocument()
    expect(screen.getByText(/BORRADOR — pendiente de revisión legal/)).toBeInTheDocument()
    expect(screen.getByText(new RegExp(`Versión ${TERMS_VERSION}`))).toBeInTheDocument()
  })

  it('the text on the coordinators has no version, it is not a legal text (T76)', () => {
    open('/legal/coordinadoras')
    expect(screen.getByRole('heading', { level: 1, name: 'Coordinadoras' })).toBeInTheDocument()
    expect(screen.getByText(/pendiente del texto de la dirección/)).toBeInTheDocument()
    expect(screen.queryByText(/Versión/)).toBeNull()
    expect(screen.getByRole('navigation', { name: 'Otros textos legales' }).querySelectorAll('a')).toHaveLength(LEGAL_ORDER.length)
  })

  it('an unknown document goes to the terms', () => {
    open('/legal/inventado')
    expect(screen.getByRole('heading', { level: 1, name: 'Términos de uso' })).toBeInTheDocument()
  })

  it('links the other three texts', () => {
    open('/legal/cookies')
    const links = screen.getByRole('navigation', { name: 'Otros textos legales' })
    expect(links.querySelectorAll('a')).toHaveLength(3)
  })

  it('privacy names every external service the app uses', () => {
    open('/legal/privacidad')
    const text = document.body.textContent
    for (const service of ['Google', 'OpenStreetMap', 'Photon', 'ui-avatars.com', 'Resend', 'Hetzner']) {
      expect(text).toContain(service)
    }
  })

  it('privacy explains the own usage measurement, its retention and what happens on deletion (T69b)', () => {
    open('/legal/privacidad')
    const text = document.body.textContent
    expect(text).toContain('Es medición propia: no sale de nuestro servidor')
    expect(text).toContain('Acciones de uso de la app: 13 meses')
    expect(text).toContain('se guardan anónimas')
    expect(text).toContain('Photon recibe tu posición redondeada a un kilómetro')
  })

  it('privacy names the association as controller with a real contact address', () => {
    open('/legal/privacidad')
    const text = document.body.textContent
    expect(text).toContain('G13821590')
    expect(text).toContain('asaltamontesfemaleclub@gmail.com')
    expect(text).not.toContain('pendiente de definir')
  })

  it.each(['privacidad', 'cookies'])('%s does not mention Google Fonts (Inter is self-hosted)', (slug) => {
    open(`/legal/${slug}`)
    expect(document.body.textContent).not.toContain('Google Fonts')
  })
})

describe('CookieNotice', () => {
  beforeEach(() => window.localStorage.clear())

  const show = () => render(<MemoryRouter><CookieNotice /></MemoryRouter>)

  it('shows, closes and remembers the decision', () => {
    const { unmount } = show()
    fireEvent.click(screen.getByText('Entendido'))
    expect(screen.queryByLabelText('Aviso de cookies')).toBeNull()
    unmount()

    show()
    expect(screen.queryByLabelText('Aviso de cookies')).toBeNull()
  })

  it('says it in one short sentence, with the link to the cookies text (T106)', () => {
    show()
    expect(screen.getByText(/Solo usamos/)).toHaveTextContent(/^Solo usamos cookies técnicas\. Más información$/)
    expect(screen.getByRole('link', { name: 'Más información' })).toHaveAttribute('href', '/legal/cookies')
  })

  it('the screen keeps room for it at the bottom only while it is open (T106)', () => {
    // Vitest does not load the CSS imports: the real stylesheet is added by hand
    const style = document.createElement('style')
    style.textContent = fs.readFileSync(path.join(import.meta.dirname, '../../features/legal/Legal.css'), 'utf8')
    document.head.append(style)
    try {
      const { container } = render(
        <MemoryRouter>
          <div className="has-legal-footer"><CookieNotice /><LegalLinks /></div>
        </MemoryRouter>,
      )
      const room = () => window.getComputedStyle(container.firstChild).getPropertyValue('--cookie-notice-space')
      expect(room()).toBe('76px')

      fireEvent.click(screen.getByText('Entendido'))
      expect(room()).toBe('')
    } finally {
      style.remove()
    }
  })

  it('stays closed after a reload, which runs the startup storage cleanup (BUG-95)', () => {
    const { unmount } = show()
    fireEvent.click(screen.getByText('Entendido'))
    unmount()

    storage.clearAppData()
    show()
    expect(screen.queryByLabelText('Aviso de cookies')).toBeNull()
  })

  it('the cleanup still removes the rest of the app data', () => {
    window.localStorage.setItem('asaltamontes.other', 'x')
    storage.clearAppData()
    expect(window.localStorage.getItem('asaltamontes.other')).toBeNull()
  })

  it('on start keeps her recent searches; on logout removes them (BUG-96)', () => {
    window.localStorage.setItem('asaltamontes.recentSearches.ana', '["laura"]')
    window.localStorage.setItem('asaltamontes.recentSearches', '["sin dueña"]')
    storage.clearAppData({ keepUserData: true })
    expect(window.localStorage.getItem('asaltamontes.recentSearches.ana')).toBe('["laura"]')
    expect(window.localStorage.getItem('asaltamontes.recentSearches')).toBeNull()

    storage.clearAppData()
    expect(window.localStorage.getItem('asaltamontes.recentSearches.ana')).toBeNull()
  })

  it('does not break when the storage throws', () => {
    const spy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked') })
    show()
    expect(screen.getByLabelText('Aviso de cookies')).toBeInTheDocument()
    spy.mockRestore()
  })
})

describe('LegalLinks', () => {
  it('is a page footer with the four legal texts (T29t)', () => {
    render(<MemoryRouter><LegalLinks /></MemoryRouter>)
    const footer = screen.getByRole('contentinfo')
    expect(footer.querySelectorAll('nav[aria-label="Información legal"] a')).toHaveLength(4)
  })
})

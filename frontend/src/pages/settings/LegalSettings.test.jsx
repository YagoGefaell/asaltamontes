import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import LegalSettings from './LegalSettings.jsx'
import { LEGAL_DOCUMENTS, LEGAL_ORDER } from '../../features/legal/legalDocuments.js'

describe('LegalSettings', () => {
  it('lists the four legal texts, each to its own page', () => {
    render(<MemoryRouter><LegalSettings /></MemoryRouter>)
    const links = screen.getAllByRole('link')
    expect(links.map((link) => link.getAttribute('href'))).toEqual(LEGAL_ORDER.map((slug) => `/legal/${slug}`))
    for (const slug of LEGAL_ORDER) {
      expect(screen.getByRole('link', { name: new RegExp(LEGAL_DOCUMENTS[slug].title) })).toBeInTheDocument()
    }
  })
})

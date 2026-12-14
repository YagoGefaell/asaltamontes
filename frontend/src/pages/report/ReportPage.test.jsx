import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import ReportPage from './ReportPage.jsx'

vi.mock('../../features/reports/services/reports.service', async (importOriginal) => ({
  ...(await importOriginal()),
  createReportRequest: vi.fn(),
}))

const renderAt = (url) =>
  render(
    <MemoryRouter initialEntries={['/origin', url]} initialIndex={1}>
      <Routes>
        <Route path="/origin" element={<p>origen</p>} />
        <Route path="/home" element={<p>inicio</p>} />
        <Route path="/report" element={<ReportPage />} />
      </Routes>
    </MemoryRouter>,
  )

describe('ReportPage', () => {
  it('shows the form with its own header and «Volver» goes back to where it was opened from', () => {
    renderAt('/report?type=USER&target=bea')
    expect(screen.getByRole('heading', { name: 'Denunciar a @bea' })).toBeInTheDocument()
    expect(screen.getByLabelText('Motivo')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(screen.getByText('origen')).toBeInTheDocument()
  })

  it('reports a chat message with its own title (T68)', () => {
    renderAt('/report?type=MESSAGE&target=m1')
    expect(screen.getByRole('heading', { name: 'Denunciar mensaje' })).toBeInTheDocument()
  })

  it('sends her home when the type or the target is missing or unknown', () => {
    renderAt('/report?type=MEDIA&target=m1')
    expect(screen.getByText('inicio')).toBeInTheDocument()
  })
})

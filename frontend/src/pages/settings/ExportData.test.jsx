import { fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ExportData from './ExportData.jsx'
import { exportMyDataRequest } from '../../features/users/services/users.service'

vi.mock('../../features/users/services/users.service', () => ({ exportMyDataRequest: vi.fn() }))

const fail = (status, extra = {}) => Object.assign(new Error('x'), { status, ...extra })

describe('ExportData', () => {
  beforeEach(() => {
    exportMyDataRequest.mockReset()
    URL.createObjectURL = vi.fn(() => 'blob:x')
    URL.revokeObjectURL = vi.fn()
  })

  it('downloads the blob as asaltamontes-export-<date>.json', async () => {
    exportMyDataRequest.mockResolvedValue(new Blob(['{}']))
    let name
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function () { name = this.download })
    render(<ExportData />)
    fireEvent.click(screen.getByRole('button', { name: 'Descargar mis datos' }))
    expect(await screen.findByText(/Descarga lista/)).toBeInTheDocument()
    expect(name).toMatch(/^asaltamontes-export-\d{4}-\d{2}-\d{2}\.json$/)
    expect(URL.revokeObjectURL).toHaveBeenCalled()
    click.mockRestore()
  })

  it('shows the daily limit and the simultaneous-downloads cap in place', async () => {
    exportMyDataRequest.mockRejectedValueOnce(fail(429, { retryAfter: 40000 }))
    render(<ExportData />)
    fireEvent.click(screen.getByRole('button', { name: 'Descargar mis datos' }))
    expect(await screen.findByText(/2 al día\). Vuelve a intentarlo mañana/)).toBeInTheDocument()
    exportMyDataRequest.mockRejectedValueOnce(fail(429, { retryAfter: 60 }))
    fireEvent.click(screen.getByRole('button', { name: 'Descargar mis datos' }))
    expect(await screen.findByText(/Hay otras descargas en curso/)).toBeInTheDocument()
  })

  it('shows a generic error for other failures', async () => {
    exportMyDataRequest.mockRejectedValue(fail(500))
    render(<ExportData />)
    fireEvent.click(screen.getByRole('button', { name: 'Descargar mis datos' }))
    expect(await screen.findByText(/No se han podido descargar/)).toBeInTheDocument()
  })
})

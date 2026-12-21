import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ReportForm from './ReportForm.jsx'
import ReportMenu from './ReportMenu.jsx'
import { createReportRequest } from '../services/reports.service'

vi.mock('../services/reports.service', async (importOriginal) => ({
  ...(await importOriginal()),
  createReportRequest: vi.fn(),
}))

const navigate = vi.hoisted(() => vi.fn())
vi.mock('react-router-dom', async (importOriginal) => ({ ...(await importOriginal()), useNavigate: () => navigate }))

const renderSheet = (onDone = vi.fn()) =>
  render(<ReportForm targetType="POST" target="p1" onDone={onDone} />)
const pick = (reason) => fireEvent.change(screen.getByLabelText('Motivo'), { target: { value: reason } })
const send = () => fireEvent.click(screen.getByRole('button', { name: 'Enviar denuncia' }))

beforeEach(() => vi.clearAllMocks())

describe('ReportForm', () => {
  it('needs a reason before sending', () => {
    renderSheet()
    expect(screen.getByRole('button', { name: 'Enviar denuncia' })).toBeDisabled()
  })

  it('sends the report and says it was received', async () => {
    createReportRequest.mockResolvedValue({})
    renderSheet()
    pick('SPAM')
    send()
    expect(await screen.findByText(/Hemos recibido tu denuncia/)).toBeInTheDocument()
    expect(createReportRequest).toHaveBeenCalledWith({ targetType: 'POST', target: 'p1', reason: 'SPAM', details: '' })
  })

  it('requires details for «Otro motivo»', () => {
    renderSheet()
    pick('OTHER')
    expect(screen.getByRole('button', { name: 'Enviar denuncia' })).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Cuéntanos qué ha pasado'), { target: { value: 'Me escribe sin parar' } })
    expect(screen.getByRole('button', { name: 'Enviar denuncia' })).toBeEnabled()
  })

  it.each([
    [{ status: 409, message: 'Ya has denunciado esto. Lo estamos revisando' }, 'Ya has denunciado esto. Lo estamos revisando'],
    [
      { status: 409, message: 'Ya revisamos tu denuncia sobre esto y no encontramos motivo para actuar' },
      'Ya revisamos tu denuncia sobre esto y no encontramos motivo para actuar',
    ],
    [{ status: 409, message: '' }, 'Ya has denunciado esto. Lo estamos revisando.'],
    [{ status: 404 }, 'Esto ya no está disponible.'],
    [{ status: 429, retryAfter: 7200 }, 'Has enviado muchas denuncias hoy. Podrás volver a denunciar en 2 horas.'],
  ])('shows %j inside the form, which stays usable', async (failure, text) => {
    createReportRequest.mockRejectedValue(Object.assign(new Error('x'), failure))
    renderSheet()
    pick('HATE')
    send()
    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Enviar denuncia' })).toBeEnabled()
  })

  it('closes with «Cerrar» after sending', async () => {
    createReportRequest.mockResolvedValue({})
    const onDone = vi.fn()
    renderSheet(onDone)
    pick('SPAM')
    send()
    fireEvent.click(await screen.findByRole('button', { name: 'Cerrar' }))
    await waitFor(() => expect(onDone).toHaveBeenCalled())
  })
})

describe('ReportMenu', () => {
  it('opens its menu and sends «Denunciar» to the report screen, not to a second sheet', () => {
    render(<ReportMenu menuTitle="Quedada" actionLabel="Denunciar quedada" targetType="EVENT" target="e1" />)
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Denunciar quedada' }))
    expect(navigate).toHaveBeenCalledWith('/report?type=EVENT&target=e1')
  })
})

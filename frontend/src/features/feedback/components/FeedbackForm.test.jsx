import { fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import FeedbackForm from './FeedbackForm.jsx'
import { sendFeedbackRequest } from '../services/feedback.service'

vi.mock('../services/feedback.service', async (importOriginal) => ({
  ...(await importOriginal()),
  sendFeedbackRequest: vi.fn(),
}))

const open = (onClose = vi.fn()) => render(<FeedbackForm onDone={onClose} />)
const fill = (category = 'BUG', message = 'No carga el mapa') => {
  fireEvent.change(screen.getByLabelText('¿Sobre qué quieres escribirnos?'), { target: { value: category } })
  fireEvent.change(screen.getByLabelText('Cuéntanos'), { target: { value: message } })
}
const send = () => fireEvent.click(screen.getByRole('button', { name: 'Enviar' }))

beforeEach(() => vi.clearAllMocks())

describe('FeedbackForm', () => {
  it('needs a category and a text before sending', () => {
    open()
    const button = screen.getByRole('button', { name: 'Enviar' })
    expect(button).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Cuéntanos'), { target: { value: '   ' } })
    expect(button).toBeDisabled()
    fill()
    expect(button).toBeEnabled()
  })

  it('sends the feedback and says thanks', async () => {
    sendFeedbackRequest.mockResolvedValue({})
    const onClose = vi.fn()
    open(onClose)
    fill('IDEA', 'Estaría bien un modo oscuro')
    send()
    expect(await screen.findByText(/Hemos recibido tu comentario/)).toBeInTheDocument()
    expect(sendFeedbackRequest).toHaveBeenCalledWith({ category: 'IDEA', message: 'Estaría bien un modo oscuro', pageUrl: undefined })
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar' }))
    expect(onClose).toHaveBeenCalled()
  })

  it('sends the origin screen it is given, so the feedback keeps /settings', async () => {
    sendFeedbackRequest.mockResolvedValue({})
    render(<FeedbackForm onDone={vi.fn()} pageUrl="/settings" />)
    fill()
    send()
    await screen.findByText(/Hemos recibido tu comentario/)
    expect(sendFeedbackRequest).toHaveBeenCalledWith({ category: 'BUG', message: 'No carga el mapa', pageUrl: '/settings' })
  })

  it('limits the text to 2000 characters', () => {
    open()
    expect(screen.getByLabelText('Cuéntanos')).toHaveAttribute('maxlength', '2000')
  })

  it('tells the daily limit with the wait, and stays usable', async () => {
    sendFeedbackRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 429, retryAfter: 7200 }))
    open()
    fill()
    send()
    expect(await screen.findByText('Has enviado muchos comentarios hoy. Podrás enviar otro en 2 horas.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeEnabled()
  })

  it('shows a connection error without losing the text', async () => {
    sendFeedbackRequest.mockRejectedValue(Object.assign(new Error('x'), { code: 'NETWORK_ERROR' }))
    open()
    fill()
    send()
    expect(await screen.findByText('Sin conexión con el servidor. Inténtalo de nuevo.')).toBeInTheDocument()
    expect(screen.getByLabelText('Cuéntanos')).toHaveValue('No carga el mapa')
  })
})

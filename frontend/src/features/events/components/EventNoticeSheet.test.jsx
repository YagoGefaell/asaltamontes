import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ sendEventNoticeRequest: vi.fn() }))

import { sendEventNoticeRequest } from '../services/events.service.js'
import EventNoticeSheet from './EventNoticeSheet.jsx'

const event = { id: 'e-1' }

describe('EventNoticeSheet (T88)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('sends the chosen template with her line', async () => {
    sendEventNoticeRequest.mockResolvedValue({ remaining: 2 })
    const onSent = vi.fn()
    render(<EventNoticeSheet event={event} open onClose={vi.fn()} onSent={onSent} />)
    const send = screen.getByRole('button', { name: 'Enviar aviso' })
    expect(send).toBeDisabled()

    fireEvent.click(screen.getByRole('button', { name: 'Vamos con retraso' }))
    fireEvent.change(screen.getByLabelText('Detalle (opcional)'), { target: { value: '10 min' } })
    fireEvent.click(send)

    await waitFor(() => expect(onSent).toHaveBeenCalled())
    expect(sendEventNoticeRequest).toHaveBeenCalledWith('e-1', 'DELAY', '10 min')
  })

  it('keeps the sheet open with the error, e.g. when the notices are used up', async () => {
    sendEventNoticeRequest.mockRejectedValue(new Error('Ya has enviado todos los avisos de esta quedada'))
    const onSent = vi.fn()
    render(<EventNoticeSheet event={event} open onClose={vi.fn()} onSent={onSent} />)
    fireEvent.click(screen.getByRole('button', { name: 'Aviso por lluvia' }))
    fireEvent.click(screen.getByRole('button', { name: 'Enviar aviso' }))

    expect(await screen.findByText('Ya has enviado todos los avisos de esta quedada')).toBeInTheDocument()
    expect(onSent).not.toHaveBeenCalled()
  })
})

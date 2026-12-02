import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ markMyAttendanceRequest: vi.fn() }))

import { markMyAttendanceRequest } from '../services/events.service.js'
import DidYouGoCard from './DidYouGoCard.jsx'

const open = { id: 'e-1', myStatus: 'GOING', attendanceOpen: true, myAttended: null }

describe('DidYouGoCard (T79b)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('asks those going, while attendance is open', () => {
    const { rerender } = render(<DidYouGoCard event={open} onAnswered={vi.fn()} />)
    expect(screen.getByText('¿Fuiste?')).toBeInTheDocument()
    rerender(<DidYouGoCard event={{ ...open, myStatus: 'MAYBE' }} onAnswered={vi.fn()} />)
    expect(screen.queryByText('¿Fuiste?')).not.toBeInTheDocument()
    rerender(<DidYouGoCard event={{ ...open, attendanceOpen: false }} onAnswered={vi.fn()} />)
    expect(screen.queryByText('¿Fuiste?')).not.toBeInTheDocument()
  })

  it('sends her answer and hands back the updated event', async () => {
    const updated = { ...open, myAttended: true }
    markMyAttendanceRequest.mockResolvedValue(updated)
    const onAnswered = vi.fn()
    render(<DidYouGoCard event={open} onAnswered={onAnswered} />)
    fireEvent.click(screen.getByRole('button', { name: 'Sí, fui' }))
    await waitFor(() => expect(onAnswered).toHaveBeenCalledWith(updated))
    expect(markMyAttendanceRequest).toHaveBeenCalledWith('e-1', true)
  })

  it('shows her answer and lets her change it', () => {
    render(<DidYouGoCard event={{ ...open, myAttended: false }} onAnswered={vi.fn()} />)
    expect(screen.getByText('No pudiste ir')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar' }))
    expect(screen.getByRole('button', { name: 'No pude ir' })).toBeInTheDocument()
  })

  it('says why it could not save (the organizer already marked her)', async () => {
    markMyAttendanceRequest.mockRejectedValue(new Error('La organizadora ya ha marcado tu asistencia'))
    render(<DidYouGoCard event={open} onAnswered={vi.fn()} />)
    fireEvent.click(screen.getByRole('button', { name: 'No pude ir' }))
    expect(await screen.findByText('La organizadora ya ha marcado tu asistencia')).toBeInTheDocument()
  })
})

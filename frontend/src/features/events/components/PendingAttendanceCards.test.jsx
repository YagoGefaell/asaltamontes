import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getPendingAttendanceRequest: vi.fn(), markMyAttendanceRequest: vi.fn() }))

import { getPendingAttendanceRequest, markMyAttendanceRequest } from '../services/events.service.js'
import PendingAttendanceCards from './PendingAttendanceCards.jsx'

const renderCards = () => render(<MemoryRouter><PendingAttendanceCards /></MemoryRouter>)

describe('PendingAttendanceCards (T79c)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows nothing with no events waiting', async () => {
    getPendingAttendanceRequest.mockResolvedValue([])
    const { container } = renderCards()
    await waitFor(() => expect(getPendingAttendanceRequest).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })

  it('asks for each one, links to it, and answering removes its card', async () => {
    getPendingAttendanceRequest.mockResolvedValue([
      { id: 'e1', title: 'Rodaje del sábado' }, { id: 'e2', title: 'Series' }, { id: 'e3', title: 'Trail' },
    ])
    markMyAttendanceRequest.mockResolvedValue({})
    renderCards()

    expect(await screen.findByRole('link', { name: '«Rodaje del sábado»' })).toHaveAttribute('href', '/events/e1')
    expect(screen.getAllByRole('button', { name: 'Sí, fui' })).toHaveLength(3)
    fireEvent.click(screen.getAllByRole('button', { name: 'Sí, fui' })[0])
    await waitFor(() => expect(markMyAttendanceRequest).toHaveBeenCalledWith('e1', true))
    await waitFor(() => expect(screen.queryByText(/Rodaje del sábado/)).not.toBeInTheDocument())
    expect(screen.getAllByRole('button', { name: 'Sí, fui' })).toHaveLength(2)
  })

  it('says why it could not save, and keeps the card', async () => {
    getPendingAttendanceRequest.mockResolvedValue([{ id: 'e1', title: 'Rodaje' }])
    markMyAttendanceRequest.mockRejectedValue(new Error('Ya no se puede cambiar la asistencia'))
    renderCards()
    fireEvent.click(await screen.findByRole('button', { name: 'No pude ir' }))
    expect(await screen.findByText('Ya no se puede cambiar la asistencia')).toBeInTheDocument()
    expect(screen.getByText(/Rodaje/)).toBeInTheDocument()
  })
})

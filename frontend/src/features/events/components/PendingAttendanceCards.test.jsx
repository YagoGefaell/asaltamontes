import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getPendingAttendanceRequest: vi.fn(), markMyAttendanceRequest: vi.fn() }))

import { getPendingAttendanceRequest, markMyAttendanceRequest } from '../services/events.service.js'
import PendingAttendanceCards from './PendingAttendanceCards.jsx'

const renderRow = () => render(<MemoryRouter><PendingAttendanceCards /></MemoryRouter>)

describe('PendingAttendanceCards (T79c)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows nothing with no events waiting', async () => {
    getPendingAttendanceRequest.mockResolvedValue([])
    const { container } = renderRow()
    await waitFor(() => expect(getPendingAttendanceRequest).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })

  it('asks one at a time in the same row, and after the last one says thanks instead of vanishing', async () => {
    getPendingAttendanceRequest.mockResolvedValue([{ id: 'e1', title: 'Rodaje del sábado' }, { id: 'e2', title: 'Series' }])
    markMyAttendanceRequest.mockResolvedValue({})
    renderRow()

    expect(await screen.findByRole('link', { name: 'Rodaje del sábado' })).toHaveAttribute('href', '/events/e1')
    expect(screen.queryByText(/Series/)).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Sí' }))
    await waitFor(() => expect(markMyAttendanceRequest).toHaveBeenCalledWith('e1', true))
    expect(await screen.findByRole('link', { name: 'Series' })).toHaveAttribute('href', '/events/e2')

    fireEvent.click(screen.getByRole('button', { name: 'No' }))
    await waitFor(() => expect(markMyAttendanceRequest).toHaveBeenCalledWith('e2', false))
    expect(await screen.findByText('Gracias, apuntado ✓')).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('shows the whole title, with Sí and No below it (T120)', async () => {
    const title = 'Tirada larga Montserrat por la cara norte con desnivel acumulado y vuelta por el valle'
    getPendingAttendanceRequest.mockResolvedValue([{ id: 'e1', title }])
    renderRow()
    const link = await screen.findByRole('link', { name: title })
    const question = link.closest('p')
    expect(question).toHaveTextContent(`¿Fuiste a ${title}?`)
    const answers = screen.getByRole('button', { name: 'Sí' }).parentElement
    expect(answers).toContainElement(screen.getByRole('button', { name: 'No' }))
    expect(question.compareDocumentPosition(answers) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(question).not.toContainElement(answers)
  })

  it('says why it could not save in the row, and keeps asking', async () => {
    getPendingAttendanceRequest.mockResolvedValue([{ id: 'e1', title: 'Rodaje' }])
    markMyAttendanceRequest.mockRejectedValue(new Error('Ya no se puede cambiar la asistencia'))
    renderRow()
    fireEvent.click(await screen.findByRole('button', { name: 'No' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Ya no se puede cambiar la asistencia')
    expect(screen.getByRole('link', { name: 'Rodaje' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sí' })).toBeEnabled()
  })
})

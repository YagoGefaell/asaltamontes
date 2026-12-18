import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getEventsRequest: vi.fn() }))
vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))

import EventsList from './EventsList.jsx'
import { getEventsRequest } from '../services/events.service.js'

const ev = (id, startsAt, title = `Quedada ${id}`) => ({ id, title, type: 'MEETUP', startsAt, timezone: 'Europe/Madrid', attendeeCount: 0 })
const NOW = new Date('2026-11-19T10:00:00Z')

function renderList() {
  return render(<MemoryRouter><EventsList now={NOW} /></MemoryRouter>)
}

describe('EventsList (T110)', () => {
  beforeEach(() => getEventsRequest.mockReset())

  it('asks for every upcoming event and groups them by day, «Hoy» and «Mañana» in front', async () => {
    getEventsRequest.mockResolvedValue({
      items: [ev('a', '2026-11-19T17:00:00Z'), ev('b', '2026-11-20T08:00:00Z'), ev('c', '2026-11-20T10:00:00Z'), ev('d', '2026-11-25T08:00:00Z')],
      hasMore: false,
      page: 0,
    })
    renderList()
    await waitFor(() => expect(screen.getByText('Quedada a')).toBeInTheDocument())
    expect(getEventsRequest).toHaveBeenCalledWith({ page: 0 })
    const titles = screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)
    expect(titles).toEqual(['Hoy · jueves, 19 de noviembre', 'Mañana · viernes, 20 de noviembre', 'miércoles, 25 de noviembre'])
    const tomorrow = screen.getByRole('region', { name: /Mañana/ })
    expect(tomorrow).toHaveTextContent('Quedada b')
    expect(tomorrow).toHaveTextContent('Quedada c')
  })

  it('says when there are none, with a link to create the first', async () => {
    getEventsRequest.mockResolvedValue({ items: [], hasMore: false, page: 0 })
    renderList()
    expect(await screen.findByText(/Aún no hay quedadas/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Crea la primera' })).toHaveAttribute('href', '/events/new')
  })

  it('shows the error with a retry', async () => {
    getEventsRequest.mockRejectedValueOnce(new Error('Sin conexión'))
    getEventsRequest.mockResolvedValueOnce({ items: [ev('a', '2026-11-21T08:00:00Z')], hasMore: false, page: 0 })
    renderList()
    expect(await screen.findByText('Sin conexión')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Quedada a')).toBeInTheDocument()
  })
})

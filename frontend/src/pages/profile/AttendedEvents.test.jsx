import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AttendedEvents from './AttendedEvents.jsx'
import { getUserAttendedEventsRequest } from '../../features/events/services/events.service'

vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'yo' } }) }))
vi.mock('../../features/users/hooks/useUserProfile', () => ({ useUserProfile: () => ({ userProfile: null }) }))
vi.mock('../../features/events/services/events.service', () => ({ getUserAttendedEventsRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({ default: ({ event }) => <article>{event.title}</article> }))

const renderAt = (path) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/me/attended" element={<AttendedEvents />} />
        <Route path="/users/:username/attended" element={<AttendedEvents />} />
      </Routes>
    </MemoryRouter>,
  )

beforeEach(() => getUserAttendedEventsRequest.mockReset())

describe('AttendedEvents (T90, D-072)', () => {
  it('lists the events she went to, from her own profile', async () => {
    getUserAttendedEventsRequest.mockResolvedValue({ items: [{ id: 'e1', title: 'Rodaje del sábado' }], hasMore: false })
    renderAt('/me/attended')
    expect(await screen.findByText('Rodaje del sábado')).toBeTruthy()
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Quedadas a las que fuiste')
    expect(getUserAttendedEventsRequest).toHaveBeenCalledWith('yo', { page: 0 })
  })

  it('lists the ones of a friend', async () => {
    getUserAttendedEventsRequest.mockResolvedValue({ items: [{ id: 'e2', title: 'Subida al Galiñeiro' }], hasMore: false })
    renderAt('/users/ana/attended')
    expect(await screen.findByText('Subida al Galiñeiro')).toBeTruthy()
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Quedadas a las que fue')
    expect(getUserAttendedEventsRequest).toHaveBeenCalledWith('ana', { page: 0 })
  })

  it('says it in one line when there are none: with a way to find one only on her own', async () => {
    getUserAttendedEventsRequest.mockResolvedValue({ items: [], hasMore: false })
    renderAt('/me/attended')
    expect(await screen.findByText('Aún no has ido a ninguna quedada.')).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Busca una' })).toBeTruthy()
  })

  it('shows the answer of the server when it refuses', async () => {
    getUserAttendedEventsRequest.mockRejectedValueOnce(new Error('Solo sus amigas ven a qué quedadas ha ido'))
    renderAt('/users/ana/attended')
    expect(await screen.findByText('Solo sus amigas ven a qué quedadas ha ido')).toBeTruthy()
    expect(screen.queryByRole('link', { name: 'Busca una' })).toBeNull()
  })

  it('keeps the events when the next page fails, and "Cargar más" retries only that page (BUG-223)', async () => {
    getUserAttendedEventsRequest
      .mockResolvedValueOnce({ items: [{ id: 'e1', title: 'Rodaje del sábado' }], hasMore: true })
      .mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({ items: [{ id: 'e2', title: 'Subida al Galiñeiro' }], hasMore: false })
    renderAt('/me/attended')
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(getUserAttendedEventsRequest).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Cargar más' })).toBeEnabled())
    expect(screen.getByText('Rodaje del sábado')).toBeTruthy()
    expect(screen.queryByRole('alert')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Subida al Galiñeiro')).toBeTruthy()
    expect(getUserAttendedEventsRequest).toHaveBeenLastCalledWith('yo', { page: 1 })
  })
})

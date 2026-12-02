import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getEventAttendeesRequest: vi.fn(), markAttendanceRequest: vi.fn() }))

import { getEventAttendeesRequest, markAttendanceRequest } from '../services/events.service.js'
import WhoWentList from './WhoWentList.jsx'

const event = { id: 'e-1', canMarkAttendance: true, attendanceOpen: true }
const people = [
  { username: 'ana', fullName: 'Ana', attended: true },
  { username: 'bea', fullName: 'Bea', attended: null },
]

describe('WhoWentList (T79b)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getEventAttendeesRequest.mockResolvedValue({ items: people, hasMore: false, page: 0 })
  })

  it('is only for whoever marks it, while it is open', () => {
    const { rerender } = render(<WhoWentList event={{ ...event, canMarkAttendance: false }} />)
    expect(screen.queryByText('¿Quién fue?')).not.toBeInTheDocument()
    rerender(<WhoWentList event={{ ...event, attendanceOpen: false }} />)
    expect(screen.queryByText('¿Quién fue?')).not.toBeInTheDocument()
    expect(getEventAttendeesRequest).not.toHaveBeenCalled()
  })

  it('shows each one with her mark, and marks who went', async () => {
    markAttendanceRequest.mockResolvedValue(null)
    const onChanged = vi.fn()
    render(<WhoWentList event={event} onChanged={onChanged} />)
    const ana = await screen.findByRole('group', { name: '¿Fue Ana?' })
    expect(ana.querySelector('[aria-pressed="true"]')).toHaveTextContent('Fue')
    const bea = screen.getByRole('group', { name: '¿Fue Bea?' })
    expect(bea.querySelector('[aria-pressed="true"]')).toBeNull()

    fireEvent.click(screen.getAllByRole('button', { name: 'No fue' })[1])
    await waitFor(() => expect(markAttendanceRequest).toHaveBeenCalledWith('e-1', 'bea', false))
    await waitFor(() => expect(bea.querySelector('[aria-pressed="true"]')).toHaveTextContent('No fue'))
    expect(onChanged).toHaveBeenCalled()
  })
})

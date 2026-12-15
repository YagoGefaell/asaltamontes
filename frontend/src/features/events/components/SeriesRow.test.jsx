import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({
  joinSeriesRequest: vi.fn(),
  leaveSeriesRequest: vi.fn(),
  leaveEventRequest: vi.fn(),
  staySeriesRequest: vi.fn(),
}))
vi.mock('../../push/pushActions.js', () => ({ consumePushAction: vi.fn() }))

import { consumePushAction } from '../../push/pushActions.js'
import { leaveEventRequest, leaveSeriesRequest, staySeriesRequest } from '../services/events.service.js'
import SeriesRow from './SeriesRow.jsx'

const series = { active: true, frequency: 'WEEKLY', dayOfWeek: 'TUESDAY', member: true, stillInAsked: false }
const event = {
  id: 'e-1',
  status: 'SCHEDULED',
  startsAt: new Date(Date.now() + 86400000).toISOString(),
  myStatus: 'GOING',
  series,
}

describe('SeriesRow (T80b, T80c)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('asks «¿Sigues en la serie?» while it waits for her answer, instead of «Salir de la serie»', async () => {
    const asked = { ...event, series: { ...series, stillInAsked: true } }
    const answered = { ...event, series: { ...series, stillInAsked: false } }
    staySeriesRequest.mockResolvedValue(answered)
    const onChange = vi.fn()
    render(<SeriesRow event={asked} onChange={onChange} />)

    expect(screen.getByText('¿Sigues en la serie?')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Salir de la serie' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Sí' }))
    await waitFor(() => expect(onChange).toHaveBeenCalledWith(answered))
    expect(staySeriesRequest).toHaveBeenCalledWith('e-1')
  })

  it('«Salir» in the question leaves the series', async () => {
    leaveSeriesRequest.mockResolvedValue({ ...event, series: { ...series, member: false } })
    render(<SeriesRow event={{ ...event, series: { ...series, stillInAsked: true } }} onChange={vi.fn()} />)
    fireEvent.click(screen.getByRole('button', { name: 'Salir' }))
    await waitFor(() => expect(leaveSeriesRequest).toHaveBeenCalledWith('e-1'))
  })

  it('from the reminder, «Esta semana no puedo» at hand leaves only this one', async () => {
    leaveEventRequest.mockResolvedValue({ ...event, myStatus: 'CANCELLED' })
    const onChange = vi.fn()
    const { rerender } = render(<SeriesRow event={event} onChange={onChange} />)
    expect(screen.queryByRole('button', { name: 'Esta semana no puedo' })).not.toBeInTheDocument()

    rerender(<SeriesRow event={event} week="ask" onChange={onChange} />)
    fireEvent.click(screen.getByRole('button', { name: 'Esta semana no puedo' }))
    await waitFor(() => expect(onChange).toHaveBeenCalled())
    expect(leaveEventRequest).toHaveBeenCalledWith('e-1')
    expect(leaveSeriesRequest).not.toHaveBeenCalled()
  })

  it('not to its organizer, nor once it has started', () => {
    const { rerender } = render(<SeriesRow event={event} week="ask" isOrganizer onChange={vi.fn()} />)
    expect(screen.queryByRole('button', { name: 'Esta semana no puedo' })).not.toBeInTheDocument()
    rerender(<SeriesRow event={{ ...event, startsAt: new Date(Date.now() - 1000).toISOString() }} week="ask" onChange={vi.fn()} />)
    expect(screen.queryByRole('button', { name: 'Esta semana no puedo' })).not.toBeInTheDocument()
  })

  it('the button of the notification leaves this one at once', async () => {
    consumePushAction.mockResolvedValue(true)
    leaveEventRequest.mockResolvedValue({ ...event, myStatus: 'CANCELLED' })
    render(<SeriesRow event={event} week="skip" onChange={vi.fn()} />)
    await waitFor(() => expect(leaveEventRequest).toHaveBeenCalledWith('e-1'))
    expect(consumePushAction).toHaveBeenCalledWith('/events/e-1?week=skip')
  })

  it('a pasted link with week=skip only shows the button', async () => {
    consumePushAction.mockResolvedValue(false)
    render(<SeriesRow event={event} week="skip" onChange={vi.fn()} />)
    await waitFor(() => expect(consumePushAction).toHaveBeenCalled())
    expect(leaveEventRequest).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Esta semana no puedo' })).toBeInTheDocument()
  })
})

import { fireEvent, render, screen, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunityFigures from './CommunityFigures.jsx'
import { weekLabel } from '../../../features/communities/utils/weekLabel.js'
import * as service from '../../../features/communities/services/figures.service.js'

vi.mock('../../../features/communities/services/figures.service.js', () => ({
  getCommunityFiguresRequest: vi.fn(),
}))

const community = { slug: 'trail-vigo', name: 'Trail Vigo', role: 'MODERATOR', verified: true }
const weeks = Array.from({ length: 12 }, (_, i) => `2026-${i < 3 ? '09' : '10'}-${String(1 + i).padStart(2, '0')}`)
const zeros = () => Array(12).fill(0)

describe('CommunityFigures (T69c-2)', () => {
  beforeEach(() => vi.resetAllMocks())

  it('shows one row per week, the newest first, with only counts', async () => {
    const uniqueAttendees = zeros()
    uniqueAttendees[11] = 7
    uniqueAttendees[10] = 5
    service.getCommunityFiguresRequest.mockResolvedValue({
      weeks, uniqueAttendees, celebratedEvents: zeros().map((_, i) => (i === 10 ? 2 : 0)), activeOrganizers: zeros(),
    })
    render(<CommunityFigures community={community} />)

    const table = await screen.findByRole('table', { name: 'Cifras por semana' })
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(13)
    expect(within(rows[1]).getByRole('rowheader')).toHaveTextContent('Esta semana')
    expect(within(rows[1]).getAllByRole('cell').map((cell) => cell.textContent)).toEqual(['7', '0', '0'])
    expect(within(rows[2]).getAllByRole('cell').map((cell) => cell.textContent)).toEqual(['5', '2', '0'])
    expect(service.getCommunityFiguresRequest).toHaveBeenCalledWith('trail-vigo')
    expect(screen.queryByText(/Aún no hay quedadas/)).not.toBeInTheDocument()
  })

  it('says so when nothing has happened yet', async () => {
    service.getCommunityFiguresRequest.mockResolvedValue({
      weeks, uniqueAttendees: zeros(), celebratedEvents: zeros(), activeOrganizers: zeros(),
    })
    render(<CommunityFigures community={community} />)
    expect(await screen.findByText('Aún no hay quedadas celebradas en la comunidad.')).toBeInTheDocument()
  })

  it('shows the error in place and retries', async () => {
    service.getCommunityFiguresRequest.mockRejectedValueOnce(new Error('boom'))
    service.getCommunityFiguresRequest.mockResolvedValueOnce({
      weeks, uniqueAttendees: zeros(), celebratedEvents: zeros(), activeOrganizers: zeros(),
    })
    render(<CommunityFigures community={community} />)

    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByRole('table')).toBeInTheDocument()
    expect(service.getCommunityFiguresRequest).toHaveBeenCalledTimes(2)
  })

  it('labels a past week by its Monday', () => {
    expect(weekLabel('2026-12-14', false)).toMatch(/^14\u00a0dic/)
    expect(weekLabel('2026-12-14', true)).toBe('Esta semana')
  })
})

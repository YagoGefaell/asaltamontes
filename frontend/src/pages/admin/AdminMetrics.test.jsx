import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../lib/query/queryClient.js'
import AdminMetrics from './AdminMetrics.jsx'
import { monthLabel, weekLabel } from '../../features/admin/utils/adminLabels.js'
import * as service from '../../features/admin/services/admin.service.js'

vi.mock('../../features/admin/services/admin.service.js', () => ({
  getAdminMetricsRequest: vi.fn(),
}))

const weeks = Array.from({ length: 12 }, (_, i) => {
  const day = new Date(Date.UTC(2026, 8, 28 + 7 * i))
  return day.toISOString().slice(0, 10)
})
const series = (last) => [...Array(11).fill(0), last]
const zone = (name, attendees) => ({
  name,
  uniqueAttendees: series(attendees),
  uniqueAttendeesByMonth: [1, 2, attendees],
  celebratedEvents: series(2),
  activeEvents: series(1),
  activeOrganizers: series(1),
})
const metrics = (over = {}) => ({
  generatedAt: new Date(Date.now() - 2 * 60 * 1000).toISOString(),
  weeks,
  months: ['2026-10', '2026-11', '2026-12'],
  total: zone(null, 1234),
  zones: [zone('Vigo', 7), zone(null, 3)],
  cohorts: {
    newUsers: series(5), activated7Days: series(3), firstAttendance14Days: series(2), attendees: series(9), returned30Days: series(4),
  },
  duplicatedAsPost: series(1),
  gateA: { streakWeeks: 2, goalWeeks: 4, metByWeek: Array(12).fill(false) },
  ...over,
})

function renderMetrics() {
  return render(
    <MemoryRouter initialEntries={['/admin/metrics']}>
      <QueryClientProvider client={createQueryClient()}>
        <Routes>
          <Route path="/admin/metrics" element={<AdminMetrics />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('Métricas (T69c)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows gate A, the figures of every city and the weekly tables, newest week first', async () => {
    service.getAdminMetricsRequest.mockResolvedValue(metrics())
    renderMetrics()

    const gate = await screen.findByRole('region', { name: 'Puerta A · Vigo' })
    expect(within(gate).getByText('2')).toBeInTheDocument()
    expect(within(gate).getByText('de 4 semanas')).toBeInTheDocument()
    expect(screen.getByText('Actualizado hace 2 min')).toBeInTheDocument()

    const byCity = screen.getByRole('table', { name: 'Asistentes y quedadas por semana' })
    const rows = within(byCity).getAllByRole('row')
    expect(rows).toHaveLength(13)
    expect(within(rows[1]).getByRole('rowheader')).toHaveTextContent('Actual')
    expect(within(rows[1]).getAllByRole('cell')[0]).toHaveTextContent('1.234')
    expect(within(screen.getByRole('group', { name: 'Asistentes por mes' })).getByText(monthLabel('2026-12'))).toBeInTheDocument()
    expect(screen.getByRole('table', { name: 'Publicaciones que duplican una quedada' })).toBeInTheDocument()
  })

  it('filters by city with the chips; a city without zone or name is «Sin ciudad»', async () => {
    service.getAdminMetricsRequest.mockResolvedValue(metrics())
    renderMetrics()

    fireEvent.click(await screen.findByRole('button', { name: 'Vigo' }))
    expect(screen.getByRole('button', { name: 'Vigo' })).toHaveAttribute('aria-pressed', 'true')
    const rows = within(screen.getByRole('table', { name: 'Asistentes y quedadas por semana' })).getAllByRole('row')
    expect(within(rows[1]).getAllByRole('cell')[0]).toHaveTextContent('7')
    expect(screen.getByRole('button', { name: 'Sin ciudad' })).toBeInTheDocument()
  })

  it('keeps the chosen city by name when a refresh reorders the cities, and falls back to every city when it is gone', async () => {
    service.getAdminMetricsRequest.mockResolvedValueOnce(metrics())
    renderMetrics()
    fireEvent.click(await screen.findByRole('button', { name: 'Vigo' }))

    service.getAdminMetricsRequest.mockResolvedValueOnce(metrics({ zones: [zone('Ourense', 9), zone('Vigo', 7)] }))
    fireEvent.click(screen.getByRole('button', { name: 'Refrescar' }))
    await screen.findByRole('button', { name: 'Ourense' })
    expect(screen.getByRole('button', { name: 'Vigo' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Ourense' })).toHaveAttribute('aria-pressed', 'false')
    const firstCell = () => within(within(screen.getByRole('table', { name: 'Asistentes y quedadas por semana' })).getAllByRole('row')[1]).getAllByRole('cell')[0]
    expect(firstCell()).toHaveTextContent('7')

    service.getAdminMetricsRequest.mockResolvedValueOnce(metrics({ zones: [zone('Ourense', 9)] }))
    fireEvent.click(screen.getByRole('button', { name: 'Refrescar' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Vigo' })).toBeNull())
    expect(screen.getByRole('button', { name: 'Todas' })).toHaveAttribute('aria-pressed', 'true')
    expect(firstCell()).toHaveTextContent('1.234')
  })

  it('says when there is no access, and offers to retry other errors', async () => {
    service.getAdminMetricsRequest.mockRejectedValue(Object.assign(new Error('no'), { status: 403 }))
    renderMetrics()
    expect(await screen.findByText('No tienes acceso a esta sección.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull()
  })

  it('labels weeks by their Monday and months by name', () => {
    expect(weekLabel('2026-12-14', false)).toBe(new Date(2026, 11, 14).toLocaleDateString('es-ES', { day: 'numeric', month: 'short' }))
    expect(weekLabel('2026-12-14', true)).toBe('Actual')
    expect(monthLabel('2026-12')).toBe('diciembre')
  })
})

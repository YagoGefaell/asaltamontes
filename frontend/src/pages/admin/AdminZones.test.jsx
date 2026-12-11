import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminZones from './AdminZones.jsx'
import * as service from '../../features/admin/services/zones.service.js'

vi.mock('../../features/admin/services/zones.service.js', () => ({
  getAdminZonesRequest: vi.fn(),
  createZoneRequest: vi.fn(),
  updateZoneRequest: vi.fn(),
  deleteZoneRequest: vi.fn(),
  getZoneRequestsRequest: vi.fn(),
  resolveZoneRequest: vi.fn(),
}))

const VIGO = { id: 'z1', slug: 'vigo', name: 'Vigo', centerLat: 42.24, centerLng: -8.72, radiusKm: 25, country: 'ES', active: true, communityCount: 3 }
const EMPTY = { id: 'z2', slug: 'ourense', name: 'Ourense', centerLat: 42.33, centerLng: -7.86, radiusKm: 20, country: 'ES', active: false, communityCount: 0 }

describe('AdminZones (T82)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    service.getAdminZonesRequest.mockResolvedValue([VIGO, EMPTY])
    service.getZoneRequestsRequest.mockResolvedValue({ items: [], nextBefore: null })
  })

  it('lists the zones with their communities and whether they are offered', async () => {
    render(<AdminZones />)
    expect(await screen.findByText('Vigo')).toBeInTheDocument()
    expect(screen.getByText('ES · 25 km · 3 comunidades')).toBeInTheDocument()
    expect(screen.getByText('ES · 20 km · 0 comunidades · Inactiva')).toBeInTheDocument()
    expect(screen.getByText('No hay peticiones pendientes.')).toBeInTheDocument()
  })

  it('a request for a missing zone reaches the panel and is resolved in place', async () => {
    service.getZoneRequestsRequest.mockResolvedValue({
      items: [{ id: 'r1', name: 'Ourense', requesterUsername: 'ana', createdAt: '2026-12-01T10:00:00' }],
      nextBefore: 'next',
    })
    service.resolveZoneRequest.mockResolvedValue(undefined)
    render(<AdminZones />)
    const requests = within(await screen.findByRole('region', { name: 'Peticiones de zona' }))
    expect(await requests.findByText('Ourense')).toBeInTheDocument()
    expect(requests.getByText(/@ana/)).toBeInTheDocument()
    expect(requests.getByRole('button', { name: /Cargar más|Ver más/ })).toBeInTheDocument()
    fireEvent.click(requests.getByRole('button', { name: 'Resuelta' }))
    await waitFor(() => expect(requests.queryByText('Ourense')).toBeNull())
    expect(service.resolveZoneRequest).toHaveBeenCalledWith('r1')
  })

  it('adds a zone, with a decimal comma and the country in capitals', async () => {
    service.createZoneRequest.mockResolvedValue({ ...EMPTY, id: 'z3', slug: 'a-coruna', name: 'A Coruña', active: true })
    render(<AdminZones />)
    await screen.findByText('Vigo')
    const form = within(screen.getByText('Añadir zona').closest('section, div'))
    fireEvent.change(form.getByLabelText('Nombre'), { target: { value: ' A Coruña ' } })
    fireEvent.change(form.getByLabelText('Latitud'), { target: { value: '43,36' } })
    fireEvent.change(form.getByLabelText('Longitud'), { target: { value: '-8.41' } })
    fireEvent.change(form.getByLabelText('Radio (km)'), { target: { value: '20' } })
    fireEvent.change(form.getByLabelText('País'), { target: { value: 'es' } })
    fireEvent.click(form.getByRole('button', { name: 'Añadir' }))
    await waitFor(() => expect(service.createZoneRequest).toHaveBeenCalledWith({
      name: 'A Coruña', centerLat: 43.36, centerLng: -8.41, radiusKm: 20, country: 'ES', active: true,
    }))
    expect(await screen.findByText('A Coruña')).toBeInTheDocument()
  })

  it('only a zone without communities can be deleted, after confirming', async () => {
    service.deleteZoneRequest.mockResolvedValue(undefined)
    render(<AdminZones />)
    await screen.findByText('Vigo')
    fireEvent.click(screen.getAllByRole('button', { name: 'Editar' })[0])
    expect(screen.queryByRole('button', { name: 'Borrar zona' })).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

    fireEvent.click(screen.getAllByRole('button', { name: 'Editar' })[1])
    fireEvent.click(screen.getByRole('button', { name: 'Borrar zona' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Borrar' }))
    await waitFor(() => expect(service.deleteZoneRequest).toHaveBeenCalledWith('z2'))
    await waitFor(() => expect(screen.queryByText('Ourense')).toBeNull())
  })
})

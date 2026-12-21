import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminZones from './AdminZones.jsx'
import * as service from '../../features/admin/services/zones.service.js'
import { searchPlaces } from '../../features/events/services/places.service.js'

vi.mock('../../features/admin/services/zones.service.js', () => ({
  getAdminZonesRequest: vi.fn(),
  createZoneRequest: vi.fn(),
  updateZoneRequest: vi.fn(),
  deleteZoneRequest: vi.fn(),
}))

vi.mock('../../features/events/services/places.service.js', () => ({ searchPlaces: vi.fn() }))

const VIGO = { id: 'z1', slug: 'vigo', name: 'Vigo', centerLat: 42.24, centerLng: -8.72, radiusKm: 25, country: 'ES', active: true, communityCount: 3, deletable: false }
const EMPTY = { id: 'z2', slug: 'ourense', name: 'Ourense', centerLat: 42.33, centerLng: -7.86, radiusKm: 20, country: 'ES', active: false, communityCount: 0, deletable: true }

describe('AdminZones (T82)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    service.getAdminZonesRequest.mockResolvedValue([VIGO, EMPTY])
  })

  it('lists the zones with their communities and whether they are offered', async () => {
    render(<AdminZones />)
    expect(await screen.findByText('Vigo')).toBeInTheDocument()
    expect(screen.getByText('ES · 25 km · 3 comunidades')).toBeInTheDocument()
    expect(screen.getByText('ES · 20 km · 0 comunidades · Inactiva')).toBeInTheDocument()
    expect(screen.queryByText('Peticiones')).toBeNull()
  })

  it('adds a zone, with a decimal comma and the country in capitals', async () => {
    const created = { ...EMPTY, id: 'z3', slug: 'a-coruna', name: 'A Coruña', active: true }
    service.createZoneRequest.mockResolvedValue(created)
    render(<AdminZones />)
    // D-081: saving places the communities again, so the counts are fetched again
    service.getAdminZonesRequest.mockResolvedValue([created, VIGO, EMPTY])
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
    await waitFor(() => expect(service.getAdminZonesRequest).toHaveBeenCalledTimes(2))
  })

  it('a place found fills the centre and the country, and the name only while it is empty', async () => {
    searchPlaces.mockResolvedValue([
      { id: 'R1', name: 'Porto', detail: 'Portugal', city: 'Porto', country: 'PT', latitude: 41.1494512, longitude: -8.6107884 },
    ])
    service.createZoneRequest.mockResolvedValue({ ...EMPTY, id: 'z3', slug: 'porto', name: 'Porto', country: 'PT', active: true })
    render(<AdminZones />)
    await screen.findByText('Vigo')
    const form = within(screen.getByText('Añadir zona').closest('section, div'))
    fireEvent.change(form.getByLabelText('Buscar lugar'), { target: { value: 'Porto' } })
    fireEvent.click(await form.findByRole('option', { name: /Porto/ }))
    expect(form.getByLabelText('Nombre')).toHaveValue('Porto')
    expect(form.getByLabelText('Latitud')).toHaveValue('41.1495')
    expect(form.getByLabelText('Longitud')).toHaveValue('-8.6108')
    expect(form.getByLabelText('País')).toHaveValue('PT')

    // A name she already wrote stays; the coordinates can still be corrected by hand
    fireEvent.change(form.getByLabelText('Nombre'), { target: { value: 'Grande Porto' } })
    fireEvent.change(form.getByLabelText('Buscar lugar'), { target: { value: 'Porto ' } })
    fireEvent.click(await form.findByRole('option', { name: /Porto/ }))
    expect(form.getByLabelText('Nombre')).toHaveValue('Grande Porto')
    fireEvent.change(form.getByLabelText('Latitud'), { target: { value: '41.15' } })
    fireEvent.change(form.getByLabelText('Radio (km)'), { target: { value: '30' } })
    fireEvent.click(form.getByRole('button', { name: 'Añadir' }))
    await waitFor(() => expect(service.createZoneRequest).toHaveBeenCalledWith({
      name: 'Grande Porto', centerLat: 41.15, centerLng: -8.6108, radiusKm: 30, country: 'PT', active: true,
    }))
    expect(searchPlaces).toHaveBeenLastCalledWith('Porto', expect.objectContaining({ near: { latitude: 41.1495, longitude: -8.6108 } }))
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

  it('a zone with only deleted or merged communities shows 0 but cannot be deleted (BUG-215)', async () => {
    service.getAdminZonesRequest.mockResolvedValue([{ ...EMPTY, deletable: false }])
    render(<AdminZones />)
    await screen.findByText('Ourense')
    fireEvent.click(screen.getByRole('button', { name: 'Editar' }))
    expect(screen.queryByRole('button', { name: 'Borrar zona' })).toBeNull()
  })
})

import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/services/eventPhotos.service.js', () => ({
  getEventMemoryRequest: vi.fn(),
  getEventPhotosRequest: vi.fn(),
}))
vi.mock('../../features/events/utils/memoryCard.js', async (importOriginal) => ({
  ...(await importOriginal()),
  loadCardImage: vi.fn(),
  renderMemoryCard: vi.fn(),
  saveMemoryCard: vi.fn(),
}))

import { getEventMemoryRequest, getEventPhotosRequest } from '../../features/events/services/eventPhotos.service.js'
import { loadCardImage, renderMemoryCard, saveMemoryCard } from '../../features/events/utils/memoryCard.js'
import EventMemory from './EventMemory.jsx'

const memory = {
  type: 'MEETUP', startsAt: '2026-12-12T08:30:00Z', timezone: 'Europe/Madrid', place: 'Madrid', distanceKm: 10,
  communityName: null, attendeeCount: 4, next: { id: 'n-1', startsAt: '2026-12-19T08:30:00Z', timezone: 'Europe/Madrid' },
}
const photo = (id) => ({ id, mine: false, urls: { thumb: `/t/${id}`, large: `/l/${id}` } })
const blob = new Blob(['card'], { type: 'image/jpeg' })

function renderPage(path = '/events/e-1/memory') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes><Route path="events/:id/memory" element={<EventMemory />} /></Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  URL.createObjectURL = vi.fn(() => 'blob:card')
  URL.revokeObjectURL = vi.fn()
  getEventMemoryRequest.mockResolvedValue(memory)
  getEventPhotosRequest.mockResolvedValue({ items: [photo('p-1'), photo('p-2')], hasMore: false, page: 0 })
  loadCardImage.mockImplementation(async (url) => ({ url, width: 10, height: 10 }))
  renderMemoryCard.mockResolvedValue(blob)
  saveMemoryCard.mockResolvedValue('shared')
})

describe('EventMemory (T89b)', () => {
  it('draws the card with the photo chosen in the gallery and saves the image', async () => {
    renderPage('/events/e-1/memory?photo=p-2')
    expect(await screen.findByAltText('Tarjeta de recuerdo de la quedada')).toHaveAttribute('src', 'blob:card')
    expect(loadCardImage).toHaveBeenCalledWith('/l/p-2')
    expect(renderMemoryCard).toHaveBeenLastCalledWith(memory, { url: '/l/p-2', width: 10, height: 10 })
    expect(screen.getByRole('radio', { name: 'Foto 2' })).toHaveAttribute('aria-checked', 'true')

    fireEvent.click(screen.getByRole('button', { name: 'Guardar imagen' }))
    await waitFor(() => expect(saveMemoryCard).toHaveBeenCalledWith(blob))
  })

  it('redraws without a photo when she picks «Sin foto»', async () => {
    renderPage()
    await screen.findByAltText('Tarjeta de recuerdo de la quedada')
    expect(loadCardImage).toHaveBeenCalledWith('/l/p-1')
    fireEvent.click(screen.getByRole('radio', { name: 'Sin foto' }))
    await waitFor(() => expect(renderMemoryCard).toHaveBeenLastCalledWith(memory, null))
  })

  it('finds the photo chosen in the gallery past the first page (BUG-183)', async () => {
    getEventPhotosRequest
      .mockResolvedValueOnce({ items: [photo('p-1'), photo('p-2')], hasMore: true, page: 0 })
      .mockResolvedValueOnce({ items: [photo('p-3'), photo('p-4')], hasMore: true, page: 1 })
    renderPage('/events/e-1/memory?photo=p-4')
    await screen.findByAltText('Tarjeta de recuerdo de la quedada')
    expect(getEventPhotosRequest).toHaveBeenLastCalledWith('e-1', { page: 1 })
    expect(loadCardImage).toHaveBeenCalledWith('/l/p-4')
    expect(loadCardImage).not.toHaveBeenCalledWith('/l/p-1')
    expect(screen.getByRole('radio', { name: 'Foto 4' })).toHaveAttribute('aria-checked', 'true')
  })

  it('offers more photos to pick from when there are more (BUG-183)', async () => {
    getEventPhotosRequest
      .mockResolvedValueOnce({ items: [photo('p-1')], hasMore: true, page: 0 })
      .mockResolvedValueOnce({ items: [photo('p-2')], hasMore: false, page: 1 })
    renderPage()
    await screen.findByAltText('Tarjeta de recuerdo de la quedada')
    fireEvent.click(screen.getByRole('button', { name: 'Más fotos' }))
    expect(await screen.findByRole('radio', { name: 'Foto 2' })).toBeInTheDocument()
    expect(getEventPhotosRequest).toHaveBeenLastCalledWith('e-1', { page: 1 })
    expect(screen.queryByRole('button', { name: 'Más fotos' })).not.toBeInTheDocument()
  })

  it('shows where saving failed, next to the button', async () => {
    saveMemoryCard.mockRejectedValueOnce(new Error('No se ha podido guardar la imagen'))
    renderPage()
    await screen.findByAltText('Tarjeta de recuerdo de la quedada')
    fireEvent.click(screen.getByRole('button', { name: 'Guardar imagen' }))
    expect(await screen.findByText('No se ha podido guardar la imagen')).toBeInTheDocument()
  })

  it('is only for whoever went', async () => {
    getEventMemoryRequest.mockRejectedValue(Object.assign(new Error('Solo para quienes fueron a la quedada'), { status: 403 }))
    renderPage()
    expect(await screen.findByText('Solo para quienes fueron')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ver la quedada' })).toBeInTheDocument()
    expect(renderMemoryCard).not.toHaveBeenCalled()
  })

  it('offers to retry any other error', async () => {
    getEventMemoryRequest.mockRejectedValueOnce(new Error('Error del servidor'))
    renderPage()
    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByAltText('Tarjeta de recuerdo de la quedada')).toBeInTheDocument()
  })
})

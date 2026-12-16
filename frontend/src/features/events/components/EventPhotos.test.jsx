import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/eventPhotos.service.js', () => ({
  EVENT_PHOTOS_MAX: 10,
  EVENT_PHOTOS_PAGE_SIZE: 2,
  getEventPhotosRequest: vi.fn(),
  addEventPhotoRequest: vi.fn(),
  deleteEventPhotoRequest: vi.fn(),
}))
vi.mock('../../media/services/media.service.js', async (importOriginal) => ({
  ...(await importOriginal()),
  uploadImage: vi.fn(),
}))

import { addEventPhotoRequest, deleteEventPhotoRequest, getEventPhotosRequest } from '../services/eventPhotos.service.js'
import { uploadImage } from '../../media/services/media.service.js'
import EventPhotos from './EventPhotos.jsx'

const photo = (id, mine) => ({ id, mine, urls: { thumb: `/media/event-photo/${id}/thumb.jpg` }, createdAt: '2026-12-12T10:00:00Z' })
const event = { id: 'e-1', myAttended: true, canMarkAttendance: false }

function renderPhotos(overrides = {}) {
  return render(
    <MemoryRouter>
      <EventPhotos event={{ ...event, ...overrides }} />
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  getEventPhotosRequest.mockResolvedValue({ items: [photo('p-1', true), photo('p-2', false)], hasMore: false, page: 0 })
})

describe('EventPhotos (T89b)', () => {
  it('is only for whoever went', () => {
    const { container } = renderPhotos({ myAttended: null })
    expect(container).toBeEmptyDOMElement()
    expect(getEventPhotosRequest).not.toHaveBeenCalled()
    renderPhotos({ myAttended: false })
    expect(getEventPhotosRequest).not.toHaveBeenCalled()
  })

  it('shows the gallery, removes only hers and links to the card', async () => {
    renderPhotos()
    const links = await screen.findAllByRole('link', { name: 'Compartir recuerdo con esta foto' })
    expect(links).toHaveLength(2)
    expect(links[0]).toHaveAttribute('href', '/events/e-1/memory?photo=p-1')
    expect(screen.getAllByRole('button', { name: 'Borrar foto' })).toHaveLength(1)
    expect(screen.getByRole('link', { name: 'Compartir recuerdo' })).toHaveAttribute('href', '/events/e-1/memory')
  })

  it('lets who marks the attendance remove any', async () => {
    renderPhotos({ canMarkAttendance: true })
    await screen.findAllByRole('link', { name: 'Compartir recuerdo con esta foto' })
    expect(screen.getAllByRole('button', { name: 'Borrar foto' })).toHaveLength(2)
  })

  it('uploads a photo and adds it to the event', async () => {
    uploadImage.mockResolvedValue({ id: 'm-9' })
    addEventPhotoRequest.mockResolvedValue(photo('m-9', true))
    renderPhotos()
    await screen.findAllByRole('link', { name: 'Compartir recuerdo con esta foto' })
    const file = new File(['x'], 'foto.jpg', { type: 'image/jpeg' })
    fireEvent.change(screen.getByTestId('event-photos-input'), { target: { files: [file] } })
    await waitFor(() => expect(addEventPhotoRequest).toHaveBeenCalledWith('e-1', 'm-9'))
    expect(uploadImage).toHaveBeenCalledWith(file, 'EVENT_PHOTO')
    expect(await screen.findAllByRole('link', { name: 'Compartir recuerdo con esta foto' })).toHaveLength(3)
  })

  it('says the limit in place when she already has 10', async () => {
    getEventPhotosRequest.mockResolvedValue({
      items: Array.from({ length: 10 }, (_, i) => photo(`p-${i}`, true)), hasMore: false, page: 0,
    })
    renderPhotos()
    await screen.findAllByRole('link', { name: 'Compartir recuerdo con esta foto' })
    expect(screen.getByRole('button', { name: /Añadir fotos/ })).toBeDisabled()
  })

  it('confirms before deleting and takes it out of the gallery', async () => {
    deleteEventPhotoRequest.mockResolvedValue()
    renderPhotos()
    fireEvent.click(await screen.findByRole('button', { name: 'Borrar foto' }))
    const sheet = await screen.findByRole('dialog')
    fireEvent.click(within(sheet).getByRole('button', { name: 'Borrar' }))
    await waitFor(() => expect(deleteEventPhotoRequest).toHaveBeenCalledWith('e-1', 'p-1'))
    await waitFor(() => expect(screen.getAllByRole('link', { name: 'Compartir recuerdo con esta foto' })).toHaveLength(1))
  })

  it('keeps «Cargar más» to retry when a page fails (BUG-184)', async () => {
    getEventPhotosRequest
      .mockResolvedValueOnce({ items: [photo('p-1', true), photo('p-2', false)], hasMore: true, page: 0 })
      .mockRejectedValueOnce(new Error('No se han podido cargar las fotos'))
      .mockResolvedValueOnce({ items: [photo('p-3', false)], hasMore: false, page: 1 })
    renderPhotos()
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('No se han podido cargar las fotos')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    await waitFor(() => expect(screen.getAllByRole('link', { name: 'Compartir recuerdo con esta foto' })).toHaveLength(3))
    expect(screen.queryByText('No se han podido cargar las fotos')).not.toBeInTheDocument()
  })

  it('drops a late page of the previous event (BUG-184)', async () => {
    let resolveLate
    getEventPhotosRequest
      .mockResolvedValueOnce({ items: [photo('p-1', true)], hasMore: true, page: 0 })
      .mockImplementationOnce(() => new Promise((resolve) => { resolveLate = resolve }))
      .mockResolvedValueOnce({ items: [photo('q-1', false)], hasMore: false, page: 0 })
    const { rerender } = renderPhotos()
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    rerender(<MemoryRouter><EventPhotos event={{ ...event, id: 'e-2' }} /></MemoryRouter>)
    await waitFor(() => expect(screen.getByRole('link', { name: 'Compartir recuerdo con esta foto' }))
      .toHaveAttribute('href', '/events/e-2/memory?photo=q-1'))
    resolveLate({ items: [photo('p-2', false)], hasMore: false, page: 1 })
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(screen.getAllByRole('link', { name: 'Compartir recuerdo con esta foto' })).toHaveLength(1)
  })

  it('does not skip the photo that moves up a page after deleting one (BUG-184)', async () => {
    deleteEventPhotoRequest.mockResolvedValue()
    // Pages of 2: [p-1, p-2] [p-3, p-4]; after deleting p-1 the server has [p-2, p-3] [p-4]
    getEventPhotosRequest
      .mockResolvedValueOnce({ items: [photo('p-1', true), photo('p-2', false)], hasMore: true, page: 0 })
      .mockResolvedValueOnce({ items: [photo('p-2', false), photo('p-3', false)], hasMore: true, page: 0 })
      .mockResolvedValueOnce({ items: [photo('p-4', false)], hasMore: false, page: 1 })
    renderPhotos()
    fireEvent.click(await screen.findByRole('button', { name: 'Borrar foto' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Borrar' }))
    await waitFor(() => expect(screen.getAllByRole('link', { name: 'Compartir recuerdo con esta foto' })).toHaveLength(1))
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(screen.getAllByRole('link', { name: 'Compartir recuerdo con esta foto' })).toHaveLength(3))
    expect(getEventPhotosRequest).toHaveBeenNthCalledWith(2, 'e-1', { page: 0 })
    expect(getEventPhotosRequest).toHaveBeenNthCalledWith(3, 'e-1', { page: 1 })
    const hrefs = screen.getAllByRole('link', { name: 'Compartir recuerdo con esta foto' }).map((a) => a.getAttribute('href'))
    expect(hrefs).toEqual(['p-2', 'p-3', 'p-4'].map((id) => `/events/e-1/memory?photo=${id}`))
  })

  it('stops adding when the server says she already has 10 (BUG-185)', async () => {
    uploadImage.mockResolvedValue({ id: 'm-9' })
    addEventPhotoRequest.mockRejectedValue(Object.assign(new Error('Ya has subido 10 fotos de esta quedada'), { status: 409 }))
    renderPhotos()
    await screen.findAllByRole('link', { name: 'Compartir recuerdo con esta foto' })
    const file = new File(['x'], 'foto.jpg', { type: 'image/jpeg' })
    fireEvent.change(screen.getByTestId('event-photos-input'), { target: { files: [file] } })
    expect(await screen.findByText('Ya has subido 10 fotos de esta quedada')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Añadir fotos/ })).toBeDisabled()
  })
})

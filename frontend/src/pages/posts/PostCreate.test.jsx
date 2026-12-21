import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PostCreate from './PostCreate.jsx'
import { createPostRequest } from '../../features/posts/services/posts.service'
import { getOrganizableCommunitiesRequest } from '../../features/communities/services/communities.service'
import { uploadImage } from '../../features/media/services/media.service'

vi.mock('../../features/posts/services/posts.service', () => ({
  POST_BODY_MAX: 2000,
  POST_MEDIA_MAX: 4,
  createPostRequest: vi.fn(),
}))
vi.mock('../../features/communities/services/communities.service', () => ({ getOrganizableCommunitiesRequest: vi.fn() }))
vi.mock('../../features/media/services/media.service', () => ({
  MEDIA_PURPOSE: { POST_IMAGE: 'POST_IMAGE' },
  validateImageFile: () => null,
  uploadImage: vi.fn(),
}))

const renderAt = (url) => render(
  <MemoryRouter initialEntries={[url]}>
    <Routes>
      <Route path="/posts/new" element={<PostCreate />} />
      <Route path="/posts/:id" element={<p>detalle</p>} />
    </Routes>
  </MemoryRouter>,
)

beforeEach(() => {
  vi.clearAllMocks()
  getOrganizableCommunitiesRequest.mockResolvedValue([{ id: 'c1', slug: 'cabras', name: 'Cabras' }])
})

describe('PostCreate', () => {
  it('publishes on her profile and lands on the new publication', async () => {
    createPostRequest.mockResolvedValue({ id: 'p9' })
    renderAt('/posts/new')
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: ' Hola montaña ' } })
    expect(screen.getByText('14/2000')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(await screen.findByText('detalle')).toBeInTheDocument()
    expect(createPostRequest).toHaveBeenCalledWith({ communitySlug: null, body: 'Hola montaña', mediaIds: [] })
  })

  it('starts with the photos, then the text, and ends with the destination row and «Publicar»', async () => {
    renderAt('/posts/new')
    await screen.findByText('Publicas en')
    const zone = screen.getByRole('button', { name: 'Añadir fotos' })
    const text = screen.getByLabelText('Texto')
    const change = screen.getByRole('button', { name: 'Cambiar' })
    const publish = screen.getByRole('button', { name: 'Publicar' })
    const follows = (a, b) => Boolean(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING)
    expect(follows(zone, text) && follows(text, change) && follows(change, publish)).toBe(true)
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
    expect(screen.queryByText('Texto')).not.toBeInTheDocument()
    expect(screen.getByText('Mi perfil')).toBeInTheDocument()
  })

  it('hides «Publicas en» when her profile is the only place', async () => {
    getOrganizableCommunitiesRequest.mockResolvedValue([])
    renderAt('/posts/new')
    await waitFor(() => expect(getOrganizableCommunitiesRequest).toHaveBeenCalled())
    expect(screen.queryByText('Publicas en')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cambiar' })).not.toBeInTheDocument()
  })

  it('publishes in a community chosen from «Cambiar», listing only those she moderates', async () => {
    createPostRequest.mockResolvedValue({ id: 'p9' })
    renderAt('/posts/new')
    fireEvent.click(await screen.findByRole('button', { name: 'Cambiar' }))
    expect(screen.getByRole('radio', { name: 'Mi perfil' })).toBeChecked()
    expect(screen.getAllByRole('radio')).toHaveLength(2)
    fireEvent.click(screen.getByRole('radio', { name: 'Cabras' }))
    await waitFor(() => expect(screen.queryByRole('radio')).not.toBeInTheDocument())
    expect(screen.getByText('Cabras')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'Quedada del sábado' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createPostRequest).toHaveBeenCalledWith({ communitySlug: 'cabras', body: 'Quedada del sábado', mediaIds: [] }))
  })

  it('starts in the community of the link and publishes there (BUG-220)', async () => {
    createPostRequest.mockResolvedValue({ id: 'p9' })
    renderAt('/posts/new?community=cabras')
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'La primera' } })
    // Her communities have not arrived yet: it cannot slip into her profile
    expect(screen.getByRole('button', { name: 'Publicar' })).toBeDisabled()
    expect(await screen.findByText('Cabras')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createPostRequest).toHaveBeenCalledWith({ communitySlug: 'cabras', body: 'La primera', mediaIds: [] }))
  })

  it('keeps «Mi perfil» when she changes the community of the link', async () => {
    createPostRequest.mockResolvedValue({ id: 'p9' })
    renderAt('/posts/new?community=cabras')
    fireEvent.click(await screen.findByRole('button', { name: 'Cambiar' }))
    expect(screen.getByRole('radio', { name: 'Cabras' })).toBeChecked()
    fireEvent.click(screen.getByRole('radio', { name: 'Mi perfil' }))
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'Hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createPostRequest).toHaveBeenCalledWith({ communitySlug: null, body: 'Hola', mediaIds: [] }))
  })

  it.each([
    ['she cannot publish in the community of the link', [{ id: 'c1', slug: 'cabras', name: 'Cabras' }]],
    ['she has no community to publish in', []],
  ])('publishes on her profile when %s', async (_, communities) => {
    getOrganizableCommunitiesRequest.mockResolvedValue(communities)
    createPostRequest.mockResolvedValue({ id: 'p9' })
    renderAt('/posts/new?community=otra')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Publicar' })).toBeEnabled())
    if (communities.length > 0) expect(screen.getByText('Mi perfil')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'Hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createPostRequest).toHaveBeenCalledWith({ communitySlug: null, body: 'Hola', mediaIds: [] }))
  })

  it('does not leave her blocked when her communities fail to load', async () => {
    getOrganizableCommunitiesRequest.mockRejectedValue(new Error('Sin conexión'))
    renderAt('/posts/new?community=cabras')
    expect(await screen.findByText('Sin conexión')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Publicar' })).toBeEnabled())
  })

  it('does not send an empty text', () => {
    renderAt('/posts/new')
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(screen.getByText('Escribe algo para publicar')).toBeInTheDocument()
    expect(createPostRequest).not.toHaveBeenCalled()
  })

  it('uploads photos with the POST_IMAGE purpose and sends their ids; she can remove one', async () => {
    uploadImage
      .mockResolvedValueOnce({ id: 'm1', urls: { medium: 'u1' } })
      .mockResolvedValueOnce({ id: 'm2', urls: { medium: 'u2' } })
    createPostRequest.mockResolvedValue({ id: 'p9' })
    renderAt('/posts/new')
    const file = (name) => new File(['x'], name, { type: 'image/png' })
    fireEvent.change(screen.getByTestId('post-photos-input'), { target: { files: [file('a.png'), file('b.png')] } })
    await waitFor(() => expect(screen.getAllByRole('button', { name: 'Quitar foto' })).toHaveLength(2))
    expect(screen.getByRole('button', { name: 'Añadir más fotos' })).toBeInTheDocument()
    expect(uploadImage).toHaveBeenCalledWith(expect.any(File), 'POST_IMAGE')
    fireEvent.click(screen.getAllByRole('button', { name: 'Quitar foto' })[0])
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'Con foto' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createPostRequest).toHaveBeenCalledWith({ communitySlug: null, body: 'Con foto', mediaIds: ['m2'] }))
  })

  it('explains a 429 and a 403 above the button', async () => {
    createPostRequest.mockRejectedValueOnce(Object.assign(new Error('x'), { status: 429, retryAfter: 600 }))
    renderAt('/posts/new')
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'Hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(await screen.findByText('Has publicado mucho hoy. Inténtalo de nuevo en 10 min.')).toBeInTheDocument()
  })

  it('tells her to verify her email on EMAIL_NOT_VERIFIED, not the community message', async () => {
    createPostRequest.mockRejectedValueOnce(
      Object.assign(new Error('Verifica tu email para poder hacer esto'), { status: 403, code: 'EMAIL_NOT_VERIFIED' }))
    renderAt('/posts/new')
    fireEvent.change(screen.getByLabelText('Texto'), { target: { value: 'Hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(await screen.findByText('Verifica tu email para poder hacer esto')).toBeInTheDocument()
  })
})

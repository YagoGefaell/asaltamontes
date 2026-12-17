import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PostCard from './PostCard.jsx'
import { deletePostRequest, likePostRequest, unlikePostRequest } from '../services/posts.service'
import { setPostDuplicatesEventRequest } from '../../admin/services/admin.service'

const navigate = vi.hoisted(() => vi.fn())
vi.mock('react-router-dom', async (importOriginal) => ({ ...(await importOriginal()), useNavigate: () => navigate }))
const auth = vi.hoisted(() => ({ currentUser: { username: 'yo' } }))
vi.mock('../../auth/hooks/useAuth', () => ({ useAuth: () => auth }))
vi.mock('./PostComments', () => ({ default: ({ postId }) => <div>comentarios de {postId}</div> }))
vi.mock('../services/posts.service', () => ({
  likePostRequest: vi.fn(),
  unlikePostRequest: vi.fn(),
  deletePostRequest: vi.fn(),
}))
vi.mock('../../admin/services/admin.service', () => ({ setPostDuplicatesEventRequest: vi.fn() }))

const post = {
  id: 'p1',
  body: 'Salida larga por el Moncayo',
  createdAt: new Date().toISOString(),
  author: { username: 'ana', fullName: 'Ana Ruiz', profilePictureUrl: null },
  community: { slug: 'cabras', name: 'Cabras' },
  media: [{ thumb: 't1', medium: 'm1', large: 'l1' }],
  likeCount: 2,
  commentCount: 3,
  likedByMe: false,
  canDelete: false,
}
const renderCard = (over = {}, props = {}) =>
  render(<MemoryRouter><PostCard post={{ ...post, ...over }} {...props} /></MemoryRouter>)

beforeEach(() => vi.clearAllMocks())

describe('PostCard', () => {
  it('the photo leads to the whole post in the feed, and is not a link in the post itself (T29ah)', () => {
    const { unmount } = renderCard({ community: null })
    const link = screen.getByRole('link', { name: 'Ver la publicación completa' })
    expect(link).toHaveAttribute('href', '/posts/p1')
    expect(link.querySelector('.post-card__media img')).not.toBeNull()
    expect(document.querySelector('.post-card__media--detail')).toBeNull()
    unmount()

    render(<MemoryRouter><PostCard post={post} detail /></MemoryRouter>)
    expect(screen.queryByRole('link', { name: 'Ver la publicación completa' })).toBeNull()
    expect(document.querySelector('.post-card__media--detail')).not.toBeNull()
  })

  it('shows the author of a profile post, text, photo and counters', () => {
    renderCard({ community: null })
    expect(screen.getByRole('link', { name: 'Ana Ruiz' })).toHaveAttribute('href', '/users/ana')
    expect(screen.getByRole('article', { name: 'Publicación de Ana Ruiz' })).toBeInTheDocument()
    expect(screen.getByText('Salida larga por el Moncayo')).toBeInTheDocument()
    expect(document.querySelector('.post-card__media img')).toHaveAttribute('src', 'l1')
    // T36x: the browser picks the size it needs instead of always the 1280 px one
    expect(document.querySelector('.post-card__media img')).toHaveAttribute('srcset', 'm1 640w, l1 1280w')
    expect(screen.getByRole('button', { name: '3 comentarios' })).toBeInTheDocument()
  })

  it('a verified author carries the ✓ on her profile posts, never on a community one (T77)', () => {
    const { unmount } = renderCard({ community: null, author: { ...post.author, verified: true } })
    expect(screen.getByRole('img', { name: 'Verificada' })).toBeInTheDocument()
    unmount()
    renderCard({ author: { ...post.author, verified: true }, community: { slug: 'cabras', name: 'Cabras', imageUrl: 'c.jpg', verified: false } })
    expect(screen.queryByRole('img', { name: 'Verificada' })).not.toBeInTheDocument()
  })

  it('signs a community post with the community, and without author for who is not its staff (T38)', () => {
    renderCard({ author: null, community: { slug: 'cabras', name: 'Cabras', imageUrl: 'c.jpg', verified: true } })
    expect(screen.getByRole('article', { name: 'Publicación de Cabras' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Cabras' })).toHaveAttribute('href', '/communities/cabras')
    expect(screen.getByRole('link', { name: 'Comunidad Cabras' })).toHaveAttribute('href', '/communities/cabras')
    expect(screen.getByRole('img', { name: /verificada/i })).toBeInTheDocument()
    expect(screen.queryByText(/Publicado por/)).toBeNull()
    expect(document.querySelector('a[href^="/users/"]')).toBeNull()
    // Reporting works without knowing who wrote it
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    expect(screen.getByRole('menuitem', { name: 'Denunciar publicación' })).toBeInTheDocument()
  })

  it('tells the staff of the community who wrote it', () => {
    renderCard({ canDelete: true })
    expect(screen.getByRole('link', { name: 'Cabras' })).toBeInTheDocument()
    expect(screen.getByText(/Publicado por/)).toHaveTextContent('Publicado por @ana')
    expect(screen.getByRole('link', { name: '@ana' })).toHaveAttribute('href', '/users/ana')
    expect(screen.queryByText('Ana Ruiz')).toBeNull()
  })

  it('offers no report on her own community post', () => {
    auth.currentUser = { username: 'ana' }
    try {
      renderCard({ canDelete: true })
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      expect(screen.queryByRole('menuitem', { name: 'Denunciar publicación' })).toBeNull()
    } finally {
      auth.currentUser = { username: 'yo' }
    }
  })

  it('opens the comments in a bottom sheet from the comment button', () => {
    renderCard()
    expect(screen.queryByText('comentarios de p1')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: '3 comentarios' }))
    expect(screen.getByRole('dialog')).toHaveTextContent('comentarios de p1')
    // Always half the screen, with 1 comment or 30: the list scrolls inside
    expect(screen.getByRole('dialog')).toHaveClass('bottom-sheet--half')
  })

  it('starts with the comments open when asked (notification link)', () => {
    renderCard({}, { openComments: true })
    expect(screen.getByText('comentarios de p1')).toBeInTheDocument()
  })

  it('likes with the state the server answers and undoes it', async () => {
    likePostRequest.mockResolvedValue({ likedByMe: true, likeCount: 3 })
    unlikePostRequest.mockResolvedValue({ likedByMe: false, likeCount: 2 })
    renderCard()
    fireEvent.click(screen.getByRole('button', { name: 'Me gusta' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Quitar me gusta' })).toHaveTextContent('3'))
    fireEvent.click(screen.getByRole('button', { name: 'Quitar me gusta' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Me gusta' })).toHaveTextContent('2'))
  })

  it('shows the error in place when the like fails', async () => {
    likePostRequest.mockRejectedValue(new Error('No se ha podido dar me gusta'))
    renderCard()
    fireEvent.click(screen.getByRole('button', { name: 'Me gusta' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('No se ha podido dar me gusta')
    expect(screen.getByRole('button', { name: 'Me gusta' })).toHaveTextContent('2')
  })

  it('offers no options on her own post when she cannot delete', () => {
    renderCard({ author: { ...post.author, username: 'yo' } })
    expect(screen.queryByRole('button', { name: 'Más opciones' })).toBeNull()
  })

  it('deletes after confirming in the sheet after the menu, only when canDelete', async () => {
    deletePostRequest.mockResolvedValue()
    const onDeleted = vi.fn()
    renderCard({ canDelete: true }, { onDeleted })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Eliminar publicación' }))
    expect(deletePostRequest).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Eliminar' }))
    await waitFor(() => expect(onDeleted).toHaveBeenCalled())
    expect(deletePostRequest).toHaveBeenCalledWith('p1')
  })

  it('offers «Denunciar publicación» on another author\'s post and not on her own', () => {
    renderCard()
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Denunciar publicación' }))
    expect(navigate).toHaveBeenCalledWith('/report?type=POST&target=p1')
    expect(screen.queryByRole('menuitem', { name: 'Eliminar publicación' })).toBeNull()
  })

  it('offers the V-6 mark only when the API sends it (to an ADMIN), and toggles it (T69c)', async () => {
    const { unmount } = renderCard()
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    expect(screen.queryByRole('menuitem', { name: 'Duplica una quedada' })).toBeNull()
    unmount()

    setPostDuplicatesEventRequest.mockResolvedValue(undefined)
    renderCard({ duplicatesEvent: false })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Duplica una quedada' }))
    await waitFor(() => expect(setPostDuplicatesEventRequest).toHaveBeenCalledWith('p1', true))
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Quitar «Duplica una quedada»' }))
    await waitFor(() => expect(setPostDuplicatesEventRequest).toHaveBeenLastCalledWith('p1', false))
  })

  it('shows the error of the V-6 mark next to the actions', async () => {
    setPostDuplicatesEventRequest.mockRejectedValue(new Error('Publicación no encontrada'))
    renderCard({ duplicatesEvent: false })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Duplica una quedada' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Publicación no encontrada')
  })
})

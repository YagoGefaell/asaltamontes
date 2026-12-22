import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PostComments from './PostComments.jsx'
import {
  createCommentRequest,
  deleteCommentRequest,
  getCommentsRequest,
  likeCommentRequest,
  unlikeCommentRequest,
} from '../services/posts.service'

const navigate = vi.hoisted(() => vi.fn())
vi.mock('react-router-dom', async (importOriginal) => ({ ...(await importOriginal()), useNavigate: () => navigate }))
const auth = vi.hoisted(() => ({ currentUser: { username: 'yo' } }))
vi.mock('../../auth/hooks/useAuth', () => ({ useAuth: () => auth }))
vi.mock('../services/posts.service', () => ({
  COMMENT_BODY_MAX: 1000,
  getCommentsRequest: vi.fn(),
  createCommentRequest: vi.fn(),
  deleteCommentRequest: vi.fn(),
  likeCommentRequest: vi.fn(),
  unlikeCommentRequest: vi.fn(),
}))

const author = (username) => ({ username, fullName: username.toUpperCase(), profilePictureUrl: null })
const comment = (id, over = {}) => ({ id, body: `texto ${id}`, createdAt: new Date().toISOString(), author: author('bea'), canDelete: false, ...over })

const renderComments = (onCountChange = vi.fn()) =>
  render(<MemoryRouter><PostComments postId="p1" onCountChange={onCountChange} /></MemoryRouter>)

beforeEach(() => vi.clearAllMocks())

describe('PostComments', () => {
  it('lists the comments and loads more with the cursor', async () => {
    getCommentsRequest
      .mockResolvedValueOnce({ items: [comment('c1')], nextBefore: 'cur' })
      .mockResolvedValueOnce({ items: [comment('c2')], nextBefore: null })
    renderComments()
    expect(await screen.findByText('texto c1')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más comentarios' }))
    expect(await screen.findByText('texto c2')).toBeInTheDocument()
    expect(getCommentsRequest).toHaveBeenLastCalledWith('p1', 'cur')
  })

  it('keeps the comments when the next page fails, and the button retries only that page (BUG-219)', async () => {
    getCommentsRequest
      .mockResolvedValueOnce({ items: [comment('c1')], nextBefore: 'cur' })
      .mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({ items: [comment('c2')], nextBefore: null })
    renderComments()
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más comentarios' }))
    await waitFor(() => expect(getCommentsRequest).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Cargar más comentarios' })).toBeEnabled())
    expect(screen.getByText('texto c1')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más comentarios' }))
    expect(await screen.findByText('texto c2')).toBeInTheDocument()
    expect(screen.getByText('texto c1')).toBeInTheDocument()
    expect(getCommentsRequest).toHaveBeenLastCalledWith('p1', 'cur')
  })

  it('when the first page fails, a comment she sends does not hide the retry (BUG-219)', async () => {
    getCommentsRequest.mockRejectedValueOnce(new Error('Sin conexión'))
    createCommentRequest.mockResolvedValue(comment('c9'))
    const onCountChange = vi.fn()
    renderComments(onCountChange)
    await screen.findByRole('alert')
    fireEvent.change(screen.getByLabelText('Escribe un comentario'), { target: { value: 'Hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comentario' }))
    await waitFor(() => expect(onCountChange).toHaveBeenCalledWith(1))
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeInTheDocument()
  })

  it('a verified author carries the ✓ next to her name (T77)', async () => {
    getCommentsRequest.mockResolvedValueOnce({
      items: [comment('c1', { author: { ...author('oficial'), verified: true } }), comment('c2')], nextBefore: null,
    })
    renderComments()
    expect(await screen.findByText('texto c2')).toBeInTheDocument()
    expect(screen.getAllByRole('img', { name: 'Verificada' })).toHaveLength(1)
  })

  it('invites to comment when there are none', async () => {
    getCommentsRequest.mockResolvedValue({ items: [], nextBefore: null })
    renderComments()
    expect(await screen.findByText('Sé la primera en comentar.')).toBeInTheDocument()
  })

  it('adds her comment at the end and reports the new count', async () => {
    getCommentsRequest.mockResolvedValue({ items: [comment('c1')], nextBefore: null })
    createCommentRequest.mockResolvedValue(comment('c9', { body: 'Qué bonito' }))
    const onCountChange = vi.fn()
    renderComments(onCountChange)
    await screen.findByText('texto c1')
    fireEvent.change(screen.getByLabelText('Escribe un comentario'), { target: { value: '  Qué bonito ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comentario' }))
    expect(await screen.findByText('Qué bonito')).toBeInTheDocument()
    expect(createCommentRequest).toHaveBeenCalledWith('p1', 'Qué bonito')
    expect(onCountChange).toHaveBeenCalledWith(1)
  })

  it('a comment sent before the next page loads stays after the older ones (BUG-222)', async () => {
    const at = (minute) => `2026-12-01T10:${String(minute).padStart(2, '0')}:00Z`
    getCommentsRequest
      .mockResolvedValueOnce({ items: [comment('c1', { createdAt: at(1) })], nextBefore: 'cur' })
      .mockResolvedValueOnce({ items: [comment('c2', { createdAt: at(2) }), comment('c9', { body: 'Mío', createdAt: at(9) })], nextBefore: null })
    createCommentRequest.mockResolvedValue(comment('c9', { body: 'Mío', createdAt: at(9) }))
    renderComments()
    await screen.findByText('texto c1')
    fireEvent.change(screen.getByLabelText('Escribe un comentario'), { target: { value: 'Mío' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comentario' }))
    await screen.findByText('Mío')
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más comentarios' }))
    await screen.findByText('texto c2')
    const texts = screen.getAllByRole('listitem').map((li) => li.querySelector('.post-comment__text').textContent)
    expect(texts).toEqual([expect.stringContaining('texto c1'), expect.stringContaining('texto c2'), expect.stringContaining('Mío')])
  })

  it('shows why she cannot comment, in place', async () => {
    getCommentsRequest.mockResolvedValue({ items: [], nextBefore: null })
    createCommentRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
    renderComments()
    await screen.findByText('Sé la primera en comentar.')
    fireEvent.change(screen.getByLabelText('Escribe un comentario'), { target: { value: 'hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comentario' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('No puedes comentar en esta publicación.')
  })

  it('offers Eliminar only on the comments with canDelete (owner of the profile post, D-027) and asks first', async () => {
    getCommentsRequest.mockResolvedValue({
      items: [comment('c1', { canDelete: true }), comment('c2')],
      nextBefore: null,
    })
    deleteCommentRequest.mockResolvedValue()
    const onCountChange = vi.fn()
    renderComments(onCountChange)
    await screen.findByText('texto c1')
    // No ⋯ button any more (Yago, 2026-11-19): the menu opens by long press, right click or Enter on the comment
    expect(screen.queryByRole('button', { name: 'Más opciones del comentario' })).toBeNull()
    expect(screen.getAllByLabelText(/Mantén pulsado para ver las opciones/)).toHaveLength(2)
    fireEvent.contextMenu(screen.getAllByLabelText(/Mantén pulsado para ver las opciones/)[0], { clientX: 10, clientY: 10 })
    fireEvent.click(screen.getByRole('menuitem', { name: 'Eliminar comentario' }))
    expect(deleteCommentRequest).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Eliminar' }))
    await waitFor(() => expect(screen.queryByText('texto c1')).toBeNull())
    expect(deleteCommentRequest).toHaveBeenCalledWith('p1', 'c1')
    expect(onCountChange).toHaveBeenCalledWith(-1)
  })

  it('opens a menu only on other people\'s comments, and «Denunciar comentario» opens the report screen', async () => {
    getCommentsRequest.mockResolvedValue({
      items: [comment('c1'), comment('c2', { author: author('yo') })],
      nextBefore: null,
    })
    renderComments()
    await screen.findByText('texto c1')
    expect(screen.getAllByLabelText(/Mantén pulsado para ver las opciones/)).toHaveLength(1)
    fireEvent.keyDown(screen.getByLabelText(/Mantén pulsado para ver las opciones/), { key: 'Enter' })
    expect(screen.queryByRole('menuitem', { name: 'Eliminar comentario' })).toBeNull()
    fireEvent.click(screen.getByRole('menuitem', { name: 'Denunciar comentario' }))
    expect(navigate).toHaveBeenCalledWith('/report?type=COMMENT&target=c1')
  })

  describe('me gusta (T50b)', () => {
    it('likes at once, shows the count from the server, and unlikes', async () => {
      getCommentsRequest.mockResolvedValue({ items: [comment('c1', { likeCount: 2, likedByMe: false })], nextBefore: null })
      let answer
      likeCommentRequest.mockReturnValue(new Promise((resolve) => { answer = resolve }))
      renderComments()

      expect(await screen.findByRole('button', { name: 'Me gusta el comentario de BEA' })).toHaveTextContent('2')
      fireEvent.click(screen.getByRole('button', { name: 'Me gusta el comentario de BEA' }))
      // Optimistic: before the server answers
      expect(screen.getByRole('button', { name: 'Quitar me gusta al comentario de BEA' })).toHaveAttribute('aria-pressed', 'true')
      expect(screen.getByRole('button', { name: 'Quitar me gusta al comentario de BEA' })).toHaveTextContent('3')
      answer({ likedByMe: true, likeCount: 5 })
      await waitFor(() => expect(screen.getByRole('button', { name: 'Quitar me gusta al comentario de BEA' })).toHaveTextContent('5'))
      expect(likeCommentRequest).toHaveBeenCalledWith('p1', 'c1')

      unlikeCommentRequest.mockResolvedValue({ likedByMe: false, likeCount: 4 })
      fireEvent.click(screen.getByRole('button', { name: 'Quitar me gusta al comentario de BEA' }))
      await waitFor(() => expect(screen.getByRole('button', { name: 'Me gusta el comentario de BEA' })).toHaveTextContent('4'))
      expect(unlikeCommentRequest).toHaveBeenCalledWith('p1', 'c1')
    })

    it('goes back and says so when the server refuses', async () => {
      getCommentsRequest.mockResolvedValue({ items: [comment('c1', { likeCount: 0, likedByMe: false })], nextBefore: null })
      likeCommentRequest.mockRejectedValue(new Error('No se ha podido dar me gusta'))
      renderComments()

      fireEvent.click(await screen.findByRole('button', { name: 'Me gusta el comentario de BEA' }))

      expect(await screen.findByRole('alert')).toHaveTextContent('No se ha podido dar me gusta')
      expect(screen.getByRole('button', { name: 'Me gusta el comentario de BEA' })).toHaveAttribute('aria-pressed', 'false')
      expect(screen.getByRole('button', { name: 'Me gusta el comentario de BEA' })).toHaveTextContent('')
    })

    it('shows no count when nobody likes it', async () => {
      getCommentsRequest.mockResolvedValue({ items: [comment('c1')], nextBefore: null })
      renderComments()
      expect(await screen.findByText('texto c1')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Me gusta el comentario de BEA' })).toHaveTextContent('')
    })
  })
})

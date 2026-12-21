import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../lib/query/queryClient.js'
import { getExplorePostsRequest, likePostRequest } from '../../features/posts/services/posts.service'
import ExploreViewer from './ExploreViewer.jsx'

// The real PostCard: the viewer keeps in the Explore cache what she does in it (BUG-221)
vi.mock('../../features/posts/services/posts.service', () => ({
  getExplorePostsRequest: vi.fn(),
  likePostRequest: vi.fn(),
  unlikePostRequest: vi.fn(),
  deletePostRequest: vi.fn(),
}))
vi.mock('../../features/admin/services/admin.service', () => ({ setPostDuplicatesEventRequest: vi.fn() }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'yo' } }) }))
vi.mock('../../features/posts/components/PostComments', () => ({
  default: ({ onCountChange }) => <button type="button" onClick={() => onCountChange(1)}>Comentar</button>,
}))
vi.mock('../../shared/hooks/useLoadMoreOnView', () => ({ useLoadMoreOnView: () => ({ current: null }) }))

const post = (id) => ({
  id,
  body: `texto ${id}`,
  createdAt: new Date().toISOString(),
  author: { username: 'ana', fullName: 'Ana' },
  community: null,
  media: [],
  likeCount: 2,
  commentCount: 3,
  likedByMe: false,
  canDelete: false,
})

function renderViewer(client, postId = 'p1') {
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/search/explore/${postId}`]}>
        <Routes>
          <Route path="/search/explore/:postId" element={<ExploreViewer />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const card = (id) => screen.getByText(`texto ${id}`).closest('article')

describe('ExploreViewer cache (BUG-221)', () => {
  beforeEach(() => {
    window.scrollTo = vi.fn()
    vi.clearAllMocks()
    getExplorePostsRequest.mockResolvedValue({ items: [post('p1'), post('p2')], nextBefore: null })
    likePostRequest.mockResolvedValue({ likedByMe: true, likeCount: 3 })
  })

  it('a like and a comment are still there when she opens the post again, without asking again and in the same order', async () => {
    const client = createQueryClient()
    const first = renderViewer(client)
    await screen.findByText('texto p1')

    fireEvent.click(within(card('p1')).getByRole('button', { name: 'Me gusta' }))
    await within(card('p1')).findByRole('button', { name: 'Quitar me gusta' })
    fireEvent.click(within(card('p1')).getByRole('button', { name: '3 comentarios' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Comentar' }))
    expect(within(card('p1')).getByRole('button', { name: '4 comentarios' })).toBeInTheDocument()
    first.unmount()

    renderViewer(client)
    await screen.findByText('texto p1')
    const liked = within(card('p1')).getByRole('button', { name: 'Quitar me gusta' })
    expect(liked).toHaveTextContent('3')
    expect(within(card('p1')).getByRole('button', { name: '4 comentarios' })).toBeInTheDocument()
    // The other post is untouched, the order stays and nothing was asked again
    expect(within(card('p2')).getByRole('button', { name: 'Me gusta' })).toHaveTextContent('2')
    expect(screen.getAllByRole('article').map((a) => within(a).getByText(/^texto/).textContent)).toEqual(['texto p1', 'texto p2'])
    expect(getExplorePostsRequest).toHaveBeenCalledTimes(1)
  })
})

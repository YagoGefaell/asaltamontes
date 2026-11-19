import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../lib/query/queryClient.js'
import { isFormRoute } from '../../shared/layouts/formRoutes.js'
import { getExplorePostsRequest } from '../../features/posts/services/posts.service'
import ExploreGrid from '../../features/search/components/ExploreGrid.jsx'
import ExploreViewer from './ExploreViewer.jsx'

vi.mock('../../features/posts/services/posts.service', () => ({ getExplorePostsRequest: vi.fn() }))
vi.mock('../../features/posts/components/PostCard', () => ({ default: ({ post }) => <article>{post.body}</article> }))
vi.mock('../../shared/hooks/useLoadMoreOnView', () => ({ useLoadMoreOnView: () => ({ current: null }) }))
// LoadMore with a plain button, so the test can ask for the next page
vi.mock('../../shared/ui/LoadMore', () => ({
  default: ({ hasMore, onLoadMore }) => (hasMore ? <button type="button" onClick={onLoadMore}>Cargar más</button> : null),
}))

const post = (id) => ({ id, body: `texto ${id}`, author: { username: 'ana', fullName: 'Ana' }, community: null, media: [{ thumb: id, medium: id }] })

function renderAt(path, client = createQueryClient()) {
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/search" element={<ExploreGrid />} />
          <Route path="/search/explore/:postId" element={<ExploreViewer />} />
          <Route path="/posts/:id" element={<p>detalle suelto</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return client
}

describe('ExploreViewer (T53c)', () => {
  beforeEach(() => {
    window.scrollTo = vi.fn()
    getExplorePostsRequest.mockReset()
    getExplorePostsRequest.mockImplementation(async (before) => (before
      ? { items: [post('p4'), post('p5')], nextBefore: null }
      : { items: [post('p1'), post('p2'), post('p3')], nextBefore: 'C1' }))
  })

  it('opens at the tapped post, with the following ones under it', async () => {
    renderAt('/search/explore/p2')

    expect(await screen.findByText('texto p2')).toBeInTheDocument()
    expect(screen.getByText('texto p3')).toBeInTheDocument()
    expect(screen.queryByText('texto p1')).toBeNull()
  })

  it('does not ask again for what the mosaic loaded, and loads more at the end', async () => {
    const client = renderAt('/search')
    await waitFor(() => expect(screen.getAllByRole('link')).toHaveLength(3))
    expect(getExplorePostsRequest).toHaveBeenCalledTimes(1)

    // Same cache: the viewer, mounted with that client, has the posts at once
    renderAt('/search/explore/p3', client)
    expect(await screen.findByText('texto p3')).toBeInTheDocument()
    expect(getExplorePostsRequest).toHaveBeenCalledTimes(1)

    fireEvent.click(screen.getAllByRole('button', { name: 'Cargar más' }).at(-1))
    expect(await screen.findByText('texto p5')).toBeInTheDocument()
    expect(getExplorePostsRequest).toHaveBeenLastCalledWith('C1')
  })

  it('a post that is not in Explore opens on its own', async () => {
    renderAt('/search/explore/old')
    expect(await screen.findByText('detalle suelto')).toBeInTheDocument()
  })

  it('has no bottom nav, and the mosaic links to it', async () => {
    expect(isFormRoute('/search/explore/p1')).toBe(true)
    expect(isFormRoute('/search')).toBe(false)
    renderAt('/search')
    await waitFor(() => expect(screen.getAllByRole('link')[0]).toHaveAttribute('href', '/search/explore/p1'))
  })
})

import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('../../posts/services/posts.service', () => ({
  getExplorePostsRequest: vi.fn().mockResolvedValue({
    items: [
      { id: 'p1', author: null, community: { slug: 'cabras', name: 'Cabras' }, media: [{ thumb: 't1' }] },
      { id: 'p2', author: { username: 'ana', fullName: 'Ana Ruiz' }, community: null, media: [{ thumb: 't2' }] },
    ],
    nextBefore: null,
  }),
}))
vi.mock('../../../shared/hooks/useLoadMoreOnView', () => ({ useLoadMoreOnView: () => ({ current: null }) }))

import ExploreGrid from './ExploreGrid.jsx'

describe('ExploreGrid', () => {
  it('names a community post after its community, which arrives without author (T38)', async () => {
    render(<MemoryRouter><ExploreGrid /></MemoryRouter>)

    expect(await screen.findByRole('link', { name: 'Publicación de Cabras' })).toHaveAttribute('href', '/posts/p1')
    expect(screen.getByRole('link', { name: 'Publicación de Ana Ruiz' })).toHaveAttribute('href', '/posts/p2')
  })
})

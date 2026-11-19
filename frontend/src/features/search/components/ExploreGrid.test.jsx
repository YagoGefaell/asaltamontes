import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { createQueryClient } from '../../../lib/query/queryClient.js'
import { describe, expect, it, vi } from 'vitest'

vi.mock('../../posts/services/posts.service', () => ({
  getExplorePostsRequest: vi.fn().mockResolvedValue({
    items: [
      { id: 'p1', author: null, community: { slug: 'cabras', name: 'Cabras' }, media: [{ thumb: 't1' }] },
      { id: 'p2', author: { username: 'ana', fullName: 'Ana Ruiz' }, community: null, media: [{ thumb: 't2', medium: 'm2', width: 600, height: 1200 }] },
      { id: 'p3', author: { username: 'bea', fullName: 'Bea' }, community: null, media: [{ thumb: 't3', medium: 'm3', width: 1200, height: 600 }] },
    ],
    nextBefore: null,
  }),
}))
vi.mock('../../../shared/hooks/useLoadMoreOnView', () => ({ useLoadMoreOnView: () => ({ current: null }) }))

import ExploreGrid from './ExploreGrid.jsx'

describe('ExploreGrid', () => {
  it('names a community post after its community, which arrives without author (T38)', async () => {
    render(<QueryClientProvider client={createQueryClient()}><MemoryRouter><ExploreGrid /></MemoryRouter></QueryClientProvider>)

    expect(await screen.findByRole('link', { name: 'Publicación de Cabras' })).toHaveAttribute('href', '/search/explore/p1')
    expect(screen.getByRole('link', { name: 'Publicación de Ana Ruiz' })).toHaveAttribute('href', '/search/explore/p2')
  })

  it('gives each tile the shape of its photo, and the big ones a bigger image (T53b)', async () => {
    render(<QueryClientProvider client={createQueryClient()}><MemoryRouter><ExploreGrid /></MemoryRouter></QueryClientProvider>)

    const square = (await screen.findByRole('link', { name: 'Publicación de Cabras' })).closest('li')
    const tall = screen.getByRole('link', { name: 'Publicación de Ana Ruiz' }).closest('li')
    const wide = screen.getByRole('link', { name: 'Publicación de Bea' }).closest('li')
    expect(square).toHaveClass('explore-grid__tile--square')
    expect(tall).toHaveClass('explore-grid__tile--tall')
    expect(tall.style.gridRow).toBe('1 / span 2')
    // Square at column 1, tall at 2: the wide one does not fit in column 3 and goes square there
    expect(wide).toHaveClass('explore-grid__tile--square')
    expect(square.querySelector('img')).toHaveAttribute('src', 't1')
    expect(tall.querySelector('img')).toHaveAttribute('src', 'm2')
  })

  it('gives each tile the shape of its photo, and the big ones a bigger image (T53b)', async () => {
    render(<QueryClientProvider client={createQueryClient()}><MemoryRouter><ExploreGrid /></MemoryRouter></QueryClientProvider>)

    const square = (await screen.findByRole('link', { name: 'Publicación de Cabras' })).closest('li')
    const tall = screen.getByRole('link', { name: 'Publicación de Ana Ruiz' }).closest('li')
    const wide = screen.getByRole('link', { name: 'Publicación de Bea' }).closest('li')
    expect(square).toHaveClass('explore-grid__tile--square')
    expect(tall).toHaveClass('explore-grid__tile--tall')
    expect(tall.style.gridRow).toBe('1 / span 2')
    // Square at column 1, tall at 2: the wide one does not fit in column 3 and goes square there
    expect(wide).toHaveClass('explore-grid__tile--square')
    expect(square.querySelector('img')).toHaveAttribute('src', 't1')
    expect(tall.querySelector('img')).toHaveAttribute('src', 'm2')
  })
})

import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import CommunityRow from './CommunityRow.jsx'

vi.mock('../../communities/services/communities.service', () => ({
  joinCommunityRequest: vi.fn(),
  leaveCommunityRequest: vi.fn(),
}))

const community = { id: 'c1', slug: 'trail-vigo', name: 'Trail Vigo', memberCount: 3, visibility: 'PUBLIC', role: null }

const renderRow = (props) => render(<MemoryRouter><CommunityRow community={{ ...community, ...props }} /></MemoryRouter>)

describe('CommunityRow (T113)', () => {
  it('draws «Unirse» in outline, not filled', () => {
    renderRow()
    expect(screen.getByRole('button', { name: 'Unirse a la comunidad' })).toHaveClass('community-join-button--outline')
  })

  it('draws «Solicitar unirse» of a private community in outline', () => {
    renderRow({ visibility: 'PRIVATE' })
    expect(screen.getByRole('button', { name: 'Solicitar unirse' })).toHaveClass('community-join-button--outline')
  })
})

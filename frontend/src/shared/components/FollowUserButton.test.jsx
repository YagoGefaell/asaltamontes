import { fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import FollowUserButton from './FollowUserButton.jsx'

const incrementFollowing = vi.fn()
const decrementFollowing = vi.fn()
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ incrementFollowing, decrementFollowing }) }))
vi.mock('../../features/users/services/users.service', () => ({ followUserRequest: vi.fn(), unfollowUserRequest: vi.fn() }))
import { followUserRequest } from '../../features/users/services/users.service'

beforeEach(() => vi.clearAllMocks())

describe('FollowUserButton in a list (BUG-102)', () => {
  it('asking a private profile shows «Solicitado», not «Siguiendo», and counts no follow', async () => {
    followUserRequest.mockResolvedValue({ status: 'REQUESTED' })
    render(<FollowUserButton userId="cris" isPrivate />)

    fireEvent.click(screen.getByRole('button', { name: 'Solicitar seguir a cris' }))

    expect(await screen.findByText('Solicitado')).toBeTruthy()
    expect(screen.queryByText('Siguiendo')).toBeNull()
    expect(incrementFollowing).not.toHaveBeenCalled()
  })

  it('starts as «Solicitado» when the request is already pending', () => {
    render(<FollowUserButton userId="cris" isPrivate initialIsRequested />)
    expect(screen.getByRole('button', { name: 'Cancelar la solicitud a cris' })).toHaveTextContent('Solicitado')
  })

  it('keeps its own label for a public profile', () => {
    render(<FollowUserButton userId="ana" followLabel="Seguir también" />)
    expect(screen.getByRole('button', { name: 'Seguir a ana' })).toHaveTextContent('Seguir también')
  })

  it('goes in outline in a row and says «Pedir seguir» for a private profile (T113)', () => {
    render(<FollowUserButton userId="cris" isPrivate />)
    const button = screen.getByRole('button', { name: 'Solicitar seguir a cris' })
    expect(button).toHaveTextContent('Pedir seguir')
    expect(button).toHaveClass('follow-user-button--outline')
  })
})

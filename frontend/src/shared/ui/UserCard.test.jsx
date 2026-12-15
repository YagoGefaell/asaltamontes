import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('../components/FollowUserButton', () => ({
  default: ({ userId }) => <button type="button">Seguir a {userId}</button>,
}))

import UserCard from './UserCard.jsx'

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>
}

function renderCard(props = {}) {
  return render(
    <MemoryRouter initialEntries={['/search']}>
      <Routes>
        <Route path="/search" element={<UserCard fullName="Bea Pérez" username="bea_p" {...props} />} />
        <Route path="*" element={<Where />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('UserCard (BUG-171)', () => {
  it('opens her profile through a link named after her, reachable by keyboard', () => {
    renderCard()

    const link = screen.getByRole('link', { name: /Bea Pérez/ })
    expect(link).toHaveAttribute('href', '/users/bea_p')
    expect(link).toHaveAccessibleName(expect.stringContaining('@bea_p'))

    fireEvent.click(link)
    expect(screen.getByTestId('where')).toHaveTextContent('/users/bea_p')
  })

  it('keeps the follow button outside the link, as its own control', () => {
    renderCard({ showFollowButton: true })

    const link = screen.getByRole('link', { name: /Bea Pérez/ })
    const follow = screen.getByRole('button', { name: 'Seguir a bea_p' })
    expect(link).not.toContainElement(follow)
  })

  it('opens the chat from its button without leaving the list', () => {
    const onChatClick = vi.fn()
    renderCard({ showChatButton: true, onChatClick })

    fireEvent.click(screen.getByRole('button', { name: 'Abrir chat' }))

    expect(onChatClick).toHaveBeenCalledWith('bea_p')
    expect(screen.queryByTestId('where')).not.toBeInTheDocument()
  })
})

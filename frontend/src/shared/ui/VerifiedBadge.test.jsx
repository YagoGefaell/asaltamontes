import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import CommunityName from './VerifiedBadge.jsx'

describe('CommunityName', () => {
  it('shows the badge with an accessible name only when the community is verified', () => {
    const { rerender } = render(<CommunityName name="Trail Vigo" verified />)
    expect(screen.getByText('Trail Vigo')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Comunidad verificada' })).toBeInTheDocument()
    rerender(<CommunityName name="Trail Vigo" />)
    expect(screen.queryByRole('img', { name: 'Comunidad verificada' })).not.toBeInTheDocument()
  })
})

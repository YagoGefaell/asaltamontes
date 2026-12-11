import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import CommunityName, { UserName } from './VerifiedBadge.jsx'

describe('CommunityName', () => {
  it('shows the badge with an accessible name only when the community is verified', () => {
    const { rerender } = render(<CommunityName name="Trail Vigo" verified />)
    expect(screen.getByText('Trail Vigo')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Comunidad verificada' })).toBeInTheDocument()
    rerender(<CommunityName name="Trail Vigo" />)
    expect(screen.queryByRole('img', { name: 'Comunidad verificada' })).not.toBeInTheDocument()
  })
})

describe('UserName (T77)', () => {
  it('shows the same ✓ named «Verificada» only for a verified account', () => {
    const { rerender } = render(<UserName name="Asaltamontes Female" verified />)
    expect(screen.getByText('Asaltamontes Female')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Verificada' })).toBeInTheDocument()
    rerender(<UserName name="Asaltamontes Female" />)
    expect(screen.queryByRole('img', { name: 'Verificada' })).not.toBeInTheDocument()
  })
})

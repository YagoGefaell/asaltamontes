import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import CommunitySettingsPage from './CommunitySettingsPage.jsx'

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>
}

const open = (url) => render(
  <MemoryRouter initialEntries={[url]}>
    <Routes>
      <Route path="/communities/:slug/settings" element={<CommunitySettingsPage><Where /></CommunitySettingsPage>} />
      <Route path="/communities/:slug/settings/:section" element={<CommunitySettingsPage><Where /></CommunitySettingsPage>} />
      <Route path="*" element={<Where />} />
    </Routes>
  </MemoryRouter>,
)

describe('CommunitySettingsPage back button', () => {
  it('goes to the community from the menu', () => {
    open('/communities/trail-vigo/settings')
    fireEvent.click(screen.getByRole('button', { name: /volver/i }))
    expect(screen.getByTestId('where')).toHaveTextContent('/communities/trail-vigo')
  })

  it('goes back to the settings menu from a section, with no second back link', () => {
    open('/communities/trail-vigo/settings/verification')
    expect(screen.getAllByRole('button', { name: /volver/i })).toHaveLength(1)
    fireEvent.click(screen.getByRole('button', { name: /volver/i }))
    expect(screen.getByTestId('where')).toHaveTextContent('/communities/trail-vigo/settings')
  })
})

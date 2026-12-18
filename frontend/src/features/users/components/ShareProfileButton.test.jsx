import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ShareProfileButton from './ShareProfileButton.jsx'

const url = `${window.location.origin}/users/ana`

describe('ShareProfileButton (T116)', () => {
  afterEach(() => {
    delete navigator.share
    vi.restoreAllMocks()
  })

  it('opens the share sheet with the link to her profile', async () => {
    navigator.share = vi.fn().mockResolvedValue()
    render(<ShareProfileButton username="ana" />)
    fireEvent.click(screen.getByRole('button', { name: 'Compartir perfil' }))
    await waitFor(() => expect(navigator.share).toHaveBeenCalledWith({ title: '@ana', url }))
  })

  it('without the share sheet, copies the link and says so in place', async () => {
    const writeText = vi.fn().mockResolvedValue()
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    render(<ShareProfileButton username="ana" />)
    fireEvent.click(screen.getByRole('button', { name: 'Compartir perfil' }))
    expect(await screen.findByText('Enlace copiado')).toBeTruthy()
    expect(writeText).toHaveBeenCalledWith(url)
  })

  it('closing the sheet is not an error; a real failure is', async () => {
    const onError = vi.fn()
    navigator.share = vi.fn().mockRejectedValue(Object.assign(new Error('x'), { name: 'AbortError' }))
    render(<ShareProfileButton username="ana" onError={onError} />)
    fireEvent.click(screen.getByRole('button', { name: 'Compartir perfil' }))
    await waitFor(() => expect(navigator.share).toHaveBeenCalled())
    expect(onError).toHaveBeenLastCalledWith('')
    navigator.share = vi.fn().mockRejectedValue(new Error('boom'))
    fireEvent.click(screen.getByRole('button', { name: 'Compartir perfil' }))
    await waitFor(() => expect(onError).toHaveBeenLastCalledWith(expect.stringMatching(/No se ha podido compartir/)))
  })
})

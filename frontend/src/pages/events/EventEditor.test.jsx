import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/services/events.service.js', () => ({
  createEventRequest: vi.fn(),
  updateEventRequest: vi.fn(),
  publishEventRequest: vi.fn(),
}))
vi.mock('../../features/communities/services/communities.service.js', () => ({
  getEventCommunitiesRequest: vi.fn(),
}))
vi.mock('../../features/events/hooks/useEvent.js', () => ({ useEvent: vi.fn() }))
vi.mock('../../features/users/hooks/useUserProfile', () => ({ useUserProfile: () => ({ userProfile: { eventVisibility: 'FRIENDS' } }) }))
// The form itself has its own tests: here a stub that edits the title and submits
vi.mock('../../features/events/components/EventForm.jsx', () => ({
  default: ({ values, onChange, onSubmit, submitLabel, footer }) => (
    <div>
      <input aria-label="Título" value={values.title} onChange={(e) => onChange({ ...values, title: e.target.value })} />
      <input aria-label="Empieza" value={values.startsAt} onChange={(e) => onChange({ ...values, startsAt: e.target.value })} />
      <button type="button" onClick={onSubmit}>{submitLabel ?? 'Publicar'}</button>
      <p>comunidad: {values.communityId || 'ninguna'}</p>
      {footer}
    </div>
  ),
}))

import { createEventRequest, publishEventRequest, updateEventRequest } from '../../features/events/services/events.service.js'
import { getEventCommunitiesRequest } from '../../features/communities/services/communities.service.js'
import { useEvent } from '../../features/events/hooks/useEvent.js'
import EventEditor from './EventEditor.jsx'

const FUTURE = '2999-01-02T09:30'

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={['/events', path]} initialIndex={1}>
      <Routes>
        <Route path="/events" element={<p>lista</p>} />
        <Route path="/events/new" element={<EventEditor />} />
        <Route path="/events/:id/edit" element={<EventEditor />} />
        <Route path="/events/:id" element={<p>ficha</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  getEventCommunitiesRequest.mockResolvedValue([])
})

describe('EventEditor (T57c)', () => {
  it('creating publishes it', async () => {
    createEventRequest.mockResolvedValue({ id: 'e-1' })
    renderAt('/events/new')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createEventRequest).toHaveBeenCalledWith(expect.objectContaining({ title: 'Rodaje', publish: true })))
    expect(screen.getByText('Si sales, se guarda como borrador.')).toBeInTheDocument()
  })

  it('going back with something worth keeping saves it as a draft (D-053.4)', async () => {
    createEventRequest.mockResolvedValue({ id: 'e-2' })
    renderAt('/events/new')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Escaleras' } })
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: FUTURE } })
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    await waitFor(() => expect(createEventRequest).toHaveBeenCalledWith(expect.objectContaining({ title: 'Escaleras', publish: false })))
    expect(await screen.findByText('lista')).toBeInTheDocument()
  })

  it('from a community, arrives with it chosen; a community she cannot organize in is ignored (T73)', async () => {
    getEventCommunitiesRequest.mockResolvedValue([{ id: 'c1', name: 'Trail Lugo', role: 'MEMBER' }])
    renderAt('/events/new?community=c1')
    await waitFor(() => expect(getEventCommunitiesRequest).toHaveBeenCalled())
    expect(screen.getByText('comunidad: c1')).toBeInTheDocument()
    cleanup()
    renderAt('/events/new?community=otra')
    expect(await screen.findByText('comunidad: ninguna')).toBeInTheDocument()
  })

  it('going back with only a title saves nothing', async () => {
    renderAt('/events/new')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Escaleras' } })
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(await screen.findByText('lista')).toBeInTheDocument()
    expect(createEventRequest).not.toHaveBeenCalled()
  })

  it('editing a draft saves and publishes it in one go', async () => {
    const draft = {
      id: 'e-3', title: 'Borrador', type: 'MEETUP', status: 'DRAFT', canEdit: true, startsAt: '2999-01-02T08:30:00Z',
      timezone: 'Europe/Madrid',
    }
    useEvent.mockReturnValue({ event: draft, loading: false, error: null, refetch: vi.fn() })
    updateEventRequest.mockResolvedValue({ ...draft, title: 'Escaleras' })
    publishEventRequest.mockResolvedValue({ ...draft, title: 'Escaleras', status: 'SCHEDULED' })
    renderAt('/events/e-3/edit')
    expect(screen.getByText('Editar borrador')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Escaleras' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y publicar' }))
    await waitFor(() => expect(updateEventRequest).toHaveBeenCalledWith('e-3', { title: 'Escaleras' }))
    await waitFor(() => expect(publishEventRequest).toHaveBeenCalledWith('e-3'))
    expect(await screen.findByText('ficha')).toBeInTheDocument()
  })

  it('leaving a draft keeps her changes, leaving a published event does not', async () => {
    const base = { id: 'e-4', title: 'Uno', type: 'MEETUP', canEdit: true, startsAt: '2999-01-02T08:30:00Z', timezone: 'Europe/Madrid' }
    useEvent.mockReturnValue({ event: { ...base, status: 'DRAFT' }, loading: false, error: null, refetch: vi.fn() })
    updateEventRequest.mockResolvedValue(base)
    const { unmount } = renderAt('/events/e-4/edit')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Dos' } })
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    await waitFor(() => expect(updateEventRequest).toHaveBeenCalledWith('e-4', { title: 'Dos' }))
    unmount()

    vi.clearAllMocks()
    useEvent.mockReturnValue({ event: { ...base, status: 'SCHEDULED' }, loading: false, error: null, refetch: vi.fn() })
    renderAt('/events/e-4/edit')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Tres' } })
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(await screen.findByText('lista')).toBeInTheDocument()
    expect(updateEventRequest).not.toHaveBeenCalled()
  })
})

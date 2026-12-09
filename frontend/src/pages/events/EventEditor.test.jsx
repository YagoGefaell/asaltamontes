import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/services/events.service.js', () => ({
  createEventRequest: vi.fn(),
  updateEventRequest: vi.fn(),
  publishEventRequest: vi.fn(),
  getMyLastEventRequest: vi.fn(),
  getEventRequest: vi.fn(),
}))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))
vi.mock('../../features/communities/services/communities.service.js', () => ({
  getEventCommunitiesRequest: vi.fn(),
}))
vi.mock('../../features/events/hooks/useEvent.js', () => ({ useEvent: vi.fn() }))
vi.mock('../../features/users/hooks/useUserProfile', () => ({ useUserProfile: () => ({ userProfile: { eventVisibility: 'FRIENDS' } }) }))
// The form itself has its own tests: here a stub that edits the title and submits
vi.mock('../../features/events/components/EventForm.jsx', () => ({
  default: ({ values, onChange, onSubmit, submitLabel, footer, initialStep, formError }) => (
    <div>
      <input aria-label="Título" value={values.title} onChange={(e) => onChange({ ...values, title: e.target.value })} />
      <input aria-label="Empieza" value={values.startsAt} onChange={(e) => onChange({ ...values, startsAt: e.target.value })} />
      <button type="button" onClick={onSubmit}>{submitLabel ?? 'Publicar'}</button>
      <p>comunidad: {values.communityId || 'ninguna'}{values.hostedByCommunity ? ' (firmada)' : ''}</p>
      <p>empieza: {values.startsAt || '—'}</p>
      <p>punto: {values.meetingPointName || '—'}</p>
      <p>paso: {initialStep}</p>
      {formError && <p>error: {formError}</p>}
      {footer}
    </div>
  ),
}))

import {
  createEventRequest, getEventRequest, getMyLastEventRequest, publishEventRequest, updateEventRequest,
} from '../../features/events/services/events.service.js'
import { nextSameSlot } from '../../features/events/utils/eventFormSteps.js'
import { getEventCommunitiesRequest } from '../../features/communities/services/communities.service.js'
import { useEvent } from '../../features/events/hooks/useEvent.js'
import EventEditor from './EventEditor.jsx'

const FUTURE = '2999-01-02T09:30'

// The event opens with the published panel only when it has just been published (T64a, UX-8)
function Detail() {
  const { state } = useLocation()
  return <p>{state?.published ? 'ficha recién publicada' : 'ficha'}</p>
}

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={['/events', path]} initialIndex={1}>
      <Routes>
        <Route path="/events" element={<p>lista</p>} />
        <Route path="/events/new" element={<EventEditor />} />
        <Route path="/events/:id/edit" element={<EventEditor />} />
        <Route path="/events/:id" element={<Detail />} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  getEventCommunitiesRequest.mockResolvedValue([])
  getMyLastEventRequest.mockResolvedValue(null)
})

describe('EventEditor (T57c)', () => {
  it('creating publishes it', async () => {
    createEventRequest.mockResolvedValue({ id: 'e-1' })
    renderAt('/events/new')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createEventRequest).toHaveBeenCalledWith(expect.objectContaining({ title: 'Rodaje', publish: true })))
    expect(screen.queryByText(/se guarda como borrador/)).toBeNull() // she learns it by using it (Yago, PR 430)
    expect(await screen.findByText('ficha recién publicada')).toBeInTheDocument()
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
    getEventCommunitiesRequest.mockResolvedValue([{ id: 'c1', name: 'Trail Lugo', role: 'MEMBER' }, { id: 'c2', name: 'Trail Vigo', role: 'MEMBER' }])
    renderAt('/events/new?community=otra')
    await waitFor(() => expect(getMyLastEventRequest).toHaveBeenCalled())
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
    expect(await screen.findByText('ficha recién publicada')).toBeInTheDocument()
  })

  it('the limit of open events (T78) is said above the button, and leaving keeps it as a draft', async () => {
    const limit = 'Ya tienes 3 quedadas abiertas. Publica esta cuando pase alguna'
    createEventRequest.mockRejectedValueOnce(new Error(limit)).mockResolvedValueOnce({ id: 'e-9' })
    renderAt('/events/new')
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Cuarta' } })
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: FUTURE } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(await screen.findByText(`error: ${limit}`)).toBeInTheDocument()
    expect(screen.queryByText(/ficha/)).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    await waitFor(() => expect(createEventRequest).toHaveBeenLastCalledWith(expect.objectContaining({ title: 'Cuarta', publish: false })))
  })

  it('publishing a draft over the limit (T78) says it and stays in the form', async () => {
    const limit = 'Ya tienes 3 quedadas abiertas. Publica esta cuando pase alguna'
    const draft = {
      id: 'e-8', title: 'Borrador', type: 'MEETUP', status: 'DRAFT', canEdit: true, startsAt: '2999-01-02T08:30:00Z',
      timezone: 'Europe/Madrid',
    }
    useEvent.mockReturnValue({ event: draft, loading: false, error: null, refetch: vi.fn() })
    publishEventRequest.mockRejectedValue(new Error(limit))
    renderAt('/events/e-8/edit')
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y publicar' }))
    expect(await screen.findByText(`error: ${limit}`)).toBeInTheDocument()
    expect(screen.getByText('Editar borrador')).toBeInTheDocument()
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

  it('starts with her last event: its community, its slot next week, its duration, point and pace (T64a)', async () => {
    getEventCommunitiesRequest.mockResolvedValue([{ id: 'c1', name: 'Asaltamontes Vigo', role: 'OWNER' }, { id: 'c2', name: 'Trail Lugo', role: 'MEMBER' }])
    const last = {
      id: 'e-9', communityId: 'c1', hostedByCommunity: true, startsAt: '2026-12-01T18:30:00Z', timezone: 'Europe/Madrid',
      durationMin: 60, meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73, paceMinSPerKm: 390, paceMaxSPerKm: 420,
    }
    getMyLastEventRequest.mockResolvedValue(last)
    renderAt('/events/new')
    expect(await screen.findByText('comunidad: c1 (firmada)')).toBeInTheDocument()
    expect(getMyLastEventRequest).toHaveBeenCalledWith('ana')
    expect(screen.getByText(`empieza: ${nextSameSlot(last.startsAt, 'Europe/Madrid')}`)).toBeInTheDocument()
    expect(screen.getByText('punto: Castrelos')).toBeInTheDocument()
  })

  it('without a last event, her only community; what she already changed is not replaced (T64a)', async () => {
    let answer
    getEventCommunitiesRequest.mockResolvedValue([{ id: 'c1', name: 'Trail Lugo', role: 'MEMBER' }])
    getMyLastEventRequest.mockReturnValue(new Promise((resolve) => { answer = resolve }))
    renderAt('/events/new')
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: FUTURE } })
    answer({ id: 'e-8', startsAt: '2026-12-01T18:30:00Z', timezone: 'Europe/Madrid', meetingPointName: 'Castrelos', latitude: 42.2, longitude: -8.7 })
    expect(await screen.findByText('punto: Castrelos')).toBeInTheDocument()
    expect(screen.getByText(`empieza: ${FUTURE}`)).toBeInTheDocument()
    // Her last one was her own: the community is not imposed
    expect(screen.getByText('comunidad: ninguna')).toBeInTheDocument()
    cleanup()

    getMyLastEventRequest.mockResolvedValue(null)
    renderAt('/events/new')
    expect(await screen.findByText('comunidad: c1')).toBeInTheDocument()
  })

  it('opens the form even if her last event cannot be read', async () => {
    getMyLastEventRequest.mockRejectedValue(new Error('boom'))
    renderAt('/events/new')
    await waitFor(() => expect(getMyLastEventRequest).toHaveBeenCalled())
    expect(screen.getByText('empieza: —')).toBeInTheDocument()
  })
})

describe('EventEditor: «Duplicar» (T64b)', () => {
  const source = {
    id: 'e-7', title: 'Escaleras + trote 25 min', type: 'TRAINING', status: 'FINISHED', communityId: 'c1', hostedByCommunity: true,
    startsAt: '2026-12-01T18:30:00Z', timezone: 'Europe/Madrid', durationMin: 45, meetingPointName: 'Castrelos', city: 'Vigo',
    latitude: 42.21, longitude: -8.73, distanceKm: 6, level: 'BEGINNER', terrain: 'MIXED',
  }

  beforeEach(() => {
    getEventCommunitiesRequest.mockResolvedValue([{ id: 'c1', name: 'Asaltamontes Vigo', role: 'OWNER' }])
    getEventRequest.mockResolvedValue(source)
  })

  it('duplicating opens on the date step and, once she picks the day, publishes with one tap', async () => {
    createEventRequest.mockResolvedValue({ id: 'e-10' })
    renderAt('/events/new?duplicate=e-7')
    expect(await screen.findByDisplayValue('Escaleras + trote 25 min')).toBeInTheDocument()
    expect(getEventRequest).toHaveBeenCalledWith('e-7')
    expect(screen.getByText('comunidad: c1 (firmada)')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: '2999-01-05T19:30' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(createEventRequest).toHaveBeenCalledWith(expect.objectContaining({
      title: 'Escaleras + trote 25 min', type: 'TRAINING', distanceKm: 6, level: 'BEGINNER', terrain: 'MIXED', durationMin: 45,
      meetingPointName: 'Castrelos', communityId: 'c1', hostedByCommunity: true, publish: true,
    })))
    expect(await screen.findByText('ficha recién publicada')).toBeInTheDocument()
  })

  it('duplicating copies everything but the day: the time stays and the day is hers to choose', async () => {
    renderAt('/events/new?duplicate=e-7')
    expect(await screen.findByDisplayValue('Escaleras + trote 25 min')).toBeInTheDocument()
    expect(screen.getByText('empieza: T19:30')).toBeInTheDocument()
    expect(screen.getByText('punto: Castrelos')).toBeInTheDocument()
    expect(screen.getByText('paso: 1')).toBeInTheDocument()
    // Her last event is not needed: it would not replace what the copy brings
    expect(getMyLastEventRequest).not.toHaveBeenCalled()
  })

  it('a copy that cannot be read opens a new event as usual and says so', async () => {
    getEventRequest.mockRejectedValue(new Error('404'))
    renderAt('/events/new?duplicate=nope')
    expect(await screen.findByText('error: No se ha podido copiar la quedada.')).toBeInTheDocument()
    expect(screen.getByLabelText('Título')).toHaveValue('')
    expect(screen.getByText('paso: 0')).toBeInTheDocument()
  })
})

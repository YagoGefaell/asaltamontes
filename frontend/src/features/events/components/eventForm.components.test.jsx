import { useState } from 'react'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import EventForm from './EventForm.jsx'
import { EMPTY_FORM } from '../utils/eventForm.js'
import { nextSameSlot } from '../utils/eventFormSteps.js'
import { locateCity, searchPlaces } from '../services/places.service.js'
import { getSimilarEventsRequest } from '../services/events.service.js'

// Under a loaded CI/Pi the debounce plus the mocked answer can exceed the default 1 s (BUG-94)
const SLOW = { timeout: 5000 }
vi.setConfig({ testTimeout: 15000 })

// Leaflet needs a real browser layout: the picker is replaced by a stub that "taps" a point
vi.mock('./LocationPicker.jsx', () => ({
  default: ({ onChange, focus, center }) => (
    <>
      {center && <span>{`mapa abre en ${center[0]}, ${center[1]}`}</span>}
      <button type="button" onClick={() => onChange(40.5, -3.7)}>mapa</button>
      {focus && <span>{`mapa centrado en ${focus.latitude}, ${focus.longitude}`}</span>}
    </>
  ),
}))
vi.mock('../services/places.service.js', () => ({ searchPlaces: vi.fn(), locateCity: vi.fn() }))
// T78: nothing near by default; the case of the notice sets one
vi.mock('../services/events.service.js', () => ({ getSimilarEventsRequest: vi.fn(() => Promise.resolve([])) }))
vi.mock('./EventCard.jsx', () => ({ default: ({ event }) => <article data-testid="card">{event.title}</article> }))
// A saved zone (T59a): the map opens on it (never on the whole country, T64a)
const ZONE = { city: 'Madrid', latitude: 40.42, longitude: -3.7 }
const session = vi.hoisted(() => ({ currentUser: { username: 'yo', city: '' } }))
vi.mock('../../auth/hooks/useAuth', () => ({ useAuth: () => session }))

function Harness({ onSubmit, initial = EMPTY_FORM, ...props }) {
  const [values, setValues] = useState(initial)
  return <EventForm values={values} onChange={setValues} onSubmit={() => onSubmit(values)} {...props} />
}

// Most cases are not about publishing: without `publishing` the form does not ask for point, distance, level and terrain,
// and every step has the submit button
async function renderForm(props = {}) {
  const onSubmit = vi.fn()
  render(<MemoryRouter><Harness onSubmit={onSubmit} publishing={false} {...props} /></MemoryRouter>)
  await screen.findByLabelText('Título')
  return onSubmit
}

// T64a: the steps are «Qué», «Cuándo y dónde» and «Cómo»; any of them opens with a tap on its bar
async function goToStep(number) {
  fireEvent.click(screen.getByRole('button', { name: new RegExp(`^Paso ${number}:`) }))
  if (number === 2) await screen.findByText('mapa', {}, SLOW)
}

// Day and time are in «Cuándo y dónde»: it goes there, types them and comes back to where it was
function setStart(local) {
  const [date, time] = local.split('T')
  const from = screen.getAllByRole('button', { name: /^Paso \d:/ }).find((b) => b.getAttribute('aria-current') === 'step')
  fireEvent.click(screen.getByRole('button', { name: /^Paso 2:/ }))
  fireEvent.change(screen.getByLabelText('Día'), { target: { value: date } })
  fireEvent.change(screen.getByLabelText('Hora'), { target: { value: time } })
  fireEvent.click(from)
}

// T103: who organizes is a drop-down in the first step; it goes there, picks it and comes back to where it was
function organize(key) {
  const from = screen.getAllByRole('button', { name: /^Paso \d:/ }).find((b) => b.getAttribute('aria-current') === 'step')
  fireEvent.click(screen.getByRole('button', { name: /^Paso 1:/ }))
  fireEvent.change(screen.getByLabelText('Organiza'), { target: { value: key } })
  fireEvent.click(from)
}

const organizerChoices = () => [...screen.getByLabelText('Organiza').options].map((o) => o.textContent)

const currentStep = () => screen.getAllByRole('button', { name: /^Paso \d:/ })
  .find((b) => b.getAttribute('aria-current') === 'step').getAttribute('aria-label').replace(/^Paso \d: /, '')

beforeEach(() => {
  session.currentUser.homeZone = ZONE
})

describe('EventForm', () => {
  it('to publish, marks in red what is missing and takes her to the first one, without sending (Q-4, T104)', async () => {
    const onSubmit = await renderForm({
      publishing: true, initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', meetingPointName: 'Por definir' },
    })
    // Creating, the steps lead to «Publicar», on the last one; nothing is marked before she taps it
    expect(screen.queryByRole('button', { name: 'Publicar' })).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(screen.queryByText('Indica la distancia')).toBeNull()
    expect(screen.queryByText(/^Falta:/)).toBeNull()
    // T104: level and terrain start chosen, and a chosen one is not unchosen with another tap
    expect(screen.getByRole('button', { name: 'Todos los niveles' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Mixto' })).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(screen.getByRole('button', { name: 'Mixto' }))
    expect(screen.getByRole('button', { name: 'Mixto' })).toHaveAttribute('aria-pressed', 'true')

    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).not.toHaveBeenCalled()
    // …it takes her to the step of the first one, marked in red on its field
    expect(await screen.findByText('mapa', {}, SLOW)).toBeInTheDocument()
    expect(screen.getByText('Marca el punto en el mapa')).toBeInTheDocument()
    expect(screen.getByText('Escribe el punto de encuentro')).toBeInTheDocument()
    fireEvent.click(screen.getByText('mapa'))
    fireEvent.change(screen.getByRole('combobox', { name: 'Lugar' }), { target: { value: 'Castrelos' } })
    expect(screen.queryByText('Marca el punto en el mapa')).toBeNull()
    expect(screen.queryByText('Escribe el punto de encuentro')).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(screen.getByLabelText('Distancia')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByText('Indica la distancia')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Distancia'), { target: { value: '5' } })
    expect(screen.queryByText('Indica la distancia')).toBeNull()
    // Without touching level or terrain it publishes with the ones it started with
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ level: 'ALL', terrain: 'MIXED', distanceKm: '5' }))
  })

  it('a level or terrain left empty (an old draft) is marked in red on «Publicar» (T104)', async () => {
    const onSubmit = await renderForm({
      publishing: true,
      initial: {
        ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', meetingPointName: 'Castrelos', latitude: 42.2, longitude: -8.7,
        distanceKm: '5', level: '', terrain: '',
      },
    })
    await goToStep(3)
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).not.toHaveBeenCalled()
    expect(screen.getByText('Elige el nivel')).toBeInTheDocument()
    expect(screen.getByText('Elige el terreno')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Medio' }))
    fireEvent.click(screen.getByRole('button', { name: 'Trail' }))
    expect(screen.queryByText('Elige el nivel')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ level: 'INTERMEDIATE', terrain: 'TRAIL' }))
  })

  it('creating, chooses in «Cuándo» whether it repeats; editing, it is not offered (T80)', async () => {
    const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
    await goToStep(2)
    expect(screen.getByRole('button', { name: 'No' })).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(screen.getByRole('button', { name: 'Cada dos semanas' }))
    expect(screen.getByRole('button', { name: 'Cada dos semanas' })).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ repeat: 'BIWEEKLY' }))
    cleanup()
    await renderForm({ mode: 'edit', initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
    await goToStep(2)
    expect(screen.queryByRole('group', { name: 'Se repite' })).toBeNull()
  })

  it('picks the type with chips and explains the chosen one in one line (Q-7, T103); the duration with chips, or another one', async () => {
    const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
    expect(within(screen.getByRole('group', { name: 'Tipo' })).getAllByRole('button').map((b) => b.textContent))
      .toEqual(['Salida abierta', 'Entreno de comunidad', 'Carrera', 'Evento'])
    expect(screen.getByRole('button', { name: 'Salida abierta' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByText('Cualquiera puede apuntarse')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Carrera' }))
    expect(screen.getByText('Vamos juntas a una carrera: con enlace de inscripción')).toBeInTheDocument()
    expect(screen.queryByText('Cualquiera puede apuntarse')).toBeNull()
    await goToStep(3)
    expect(screen.getByLabelText('Enlace de inscripción')).toBeInTheDocument()
    await goToStep(2)
    fireEvent.click(screen.getByRole('button', { name: '1 h 30' }))
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ type: 'RACE', durationMin: '90' }))
    fireEvent.click(screen.getByRole('button', { name: 'Otra' }))
    fireEvent.change(screen.getByLabelText('Duración en minutos'), { target: { value: '200' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ durationMin: '200' }))
    expect(screen.queryByLabelText('Termina')).toBeNull()
  })

  it('shows the optional fields in a visible section, not folded away (Q-2)', async () => {
    await renderForm()
    await goToStep(3)
    expect(screen.getByRole('heading', { name: /Más detalles/ })).toBeInTheDocument()
    expect(screen.getByLabelText('Desnivel')).toBeVisible()
    expect(screen.getByLabelText('Ruta')).toBeVisible()
    expect(document.querySelector('details')).toBeNull()
  })

  it('has «Qué saber» in the optional section: what to bring, stop and regroup; the photo of the point is first (T87, T103)', async () => {
    const onSubmit = await renderForm()
    expect(screen.getByRole('button', { name: 'Añadir foto: foto del punto de encuentro' })).toBeVisible()
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    setStart('2999-01-02T09:30')
    await goToStep(3)
    expect(screen.queryByRole('button', { name: /foto del punto de encuentro/ })).toBeNull()
    fireEvent.change(screen.getByLabelText('Qué llevar'), { target: { value: 'Agua' } })
    expect(screen.queryByLabelText('Qué parada')).not.toBeInTheDocument()
    fireEvent.click(screen.getByLabelText('Hay parada'))
    fireEvent.change(screen.getByLabelText('Qué parada'), { target: { value: 'Café al final' } })
    fireEvent.change(screen.getByLabelText('Dónde se reagrupa'), { target: { value: 'En la fuente' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({
      whatToBring: 'Agua', hasStop: true, stopNote: 'Café al final', regroupPoint: 'En la fuente',
    }))
  })

  it('checks the pace range and the links', async () => {
    const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
    await goToStep(3)
    fireEvent.click(screen.getByRole('button', { name: 'Otro' }))
    fireEvent.change(screen.getByLabelText('Ritmo más rápido'), { target: { value: '420' } })
    fireEvent.change(screen.getByLabelText('Ritmo más lento'), { target: { value: '390' } })
    fireEvent.change(screen.getByLabelText('Ruta'), { target: { value: 'http://strava.com/r/1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(screen.getByText('El ritmo más rápido no puede ser mayor que el más lento')).toBeInTheDocument()
    expect(screen.getByText('El enlace de la ruta debe empezar por https://')).toBeInTheDocument()
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('offers to sign it as the community only where she is a captain (D-054, T73)', async () => {
    const communities = [{ id: 'c1', name: 'Asaltamontes Vigo', role: 'MODERATOR' }, { id: 'c2', name: 'Trail Lugo', role: 'MEMBER' }]
    await renderForm({ communities })
    // One drop-down, not a list of radios (T103)
    expect(screen.queryByRole('radio')).toBeNull()
    expect(screen.getByLabelText('Organiza')).toHaveValue('self')
    expect(organizerChoices()).toEqual(['Yo', 'Asaltamontes Vigo', 'Yo, en Asaltamontes Vigo', 'Yo, en Trail Lugo'])
  })

  it('for whoever only organizes on her own, there is nothing to choose (T103)', async () => {
    await renderForm()
    expect(screen.queryByLabelText('Organiza')).toBeNull()
    expect(screen.queryByText(/Yo, por mi cuenta/)).toBeNull()
  })

  it('associates every visible label with its field, in every step', async () => {
    await renderForm()
    let count = 0
    for (const number of [1, 2, 3]) {
      await goToStep(number)
      const labels = [...document.querySelectorAll('.input-group > label, .number-stepper > label')]
      count += labels.length
      for (const label of labels) {
        const field = label.htmlFor && document.getElementById(label.htmlFor)
        expect(field, label.textContent).toBeTruthy()
        expect(label.control).toBe(field)
      }
    }
    expect(count).toBeGreaterThan(5)
  })

  it('shows the API-mirrored errors and does not submit an invalid form', async () => {
    const onSubmit = await renderForm()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(screen.getByText('El título es obligatorio')).toBeInTheDocument()
    expect(onSubmit).not.toHaveBeenCalled()
    await goToStep(2)
    expect(screen.getByText('La fecha de inicio es obligatoria')).toBeInTheDocument()
  })

  it('submits the typed values and the point picked on the map', async () => {
    const onSubmit = await renderForm()
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    setStart('2999-01-02T09:30')
    await goToStep(2)
    fireEvent.click(screen.getByText('mapa'))
    expect(screen.getByText('Punto marcado en el mapa')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ title: 'Rodaje', latitude: 40.5, longitude: -3.7 }))
  })

  it('suggests places as she types and fills the name, the city and the point with the one she picks', async () => {
    searchPlaces.mockResolvedValue([
      { id: 'W1', name: 'Centro Comercial Vialia', detail: 'Vigo, Galicia, España', city: 'Vigo', latitude: 42.2338, longitude: -8.7114 },
    ])
    const onSubmit = await renderForm()
    await goToStep(2)
    const field = screen.getByRole('combobox', { name: 'Lugar' })
    fireEvent.focus(field)
    fireEvent.change(field, { target: { value: 'vialia' } })
    const option = await screen.findByRole('option', { name: /Centro Comercial Vialia/ }, SLOW)
    expect(searchPlaces).toHaveBeenCalledWith('vialia', expect.objectContaining({ near: { latitude: 40.42, longitude: -3.7 } }))

    fireEvent.click(option)
    expect(field).toHaveValue('Centro Comercial Vialia')
    expect(screen.getByLabelText('Ciudad')).toHaveValue('Vigo')
    expect(screen.getByText('Punto marcado en el mapa')).toBeInTheDocument()
    expect(screen.getByText('mapa centrado en 42.2338, -8.7114')).toBeInTheDocument()
    expect(screen.queryByRole('listbox')).toBeNull()

    await goToStep(1)
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    setStart('2999-01-02T09:30')
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({
      meetingPointName: 'Centro Comercial Vialia', city: 'Vigo', latitude: 42.2338, longitude: -8.7114,
    }))
  })

  it('keeps a free-text place, picks with the keyboard and says when nothing is found', async () => {
    searchPlaces.mockResolvedValueOnce([])
    await renderForm()
    await goToStep(2)
    const field = screen.getByRole('combobox', { name: 'Lugar' })
    fireEvent.focus(field)
    fireEvent.change(field, { target: { value: 'Fuente de la Teja' } })
    expect(await screen.findByText(/Sin resultados/, {}, SLOW)).toBeInTheDocument()
    expect(field).toHaveValue('Fuente de la Teja')

    searchPlaces.mockResolvedValueOnce([
      { id: 'N1', name: 'Jaca', detail: 'Aragón', city: 'Jaca', latitude: 42.57, longitude: -0.55 },
    ])
    fireEvent.change(field, { target: { value: 'jaca' } })
    await screen.findByRole('option', { name: /Jaca/ }, SLOW)
    fireEvent.keyDown(field, { key: 'ArrowDown' })
    expect(screen.getByRole('option', { name: /Jaca/ })).toHaveAttribute('aria-selected', 'true')
    fireEvent.keyDown(field, { key: 'Enter' })
    expect(screen.getByLabelText('Ciudad')).toHaveValue('Jaca')
  })

  it('ranks the suggestions near the city of her profile until she marks a point', async () => {
    session.currentUser.city = 'Vigo'
    session.currentUser.homeZone = null
    locateCity.mockResolvedValue({ latitude: 42.23, longitude: -8.72 })
    searchPlaces.mockResolvedValue([])
    try {
      await renderForm()
      await goToStep(2)
      await waitFor(() => expect(locateCity).toHaveBeenCalledWith('Vigo', expect.anything()))
      const field = screen.getByRole('combobox', { name: 'Lugar' })
      fireEvent.focus(field)
      fireEvent.change(field, { target: { value: 'vialia' } })
      await waitFor(() => expect(searchPlaces).toHaveBeenCalledWith('vialia', expect.objectContaining({
        near: { latitude: 42.23, longitude: -8.72 },
      })))
    } finally {
      session.currentUser.city = ''
    }
  })

  describe('"Usar mi ubicación"', () => {
    const getCurrentPosition = vi.fn()
    beforeEach(() => {
      Object.defineProperty(window, 'isSecureContext', { value: true, configurable: true })
      Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true })
    })
    afterEach(() => {
      delete window.isSecureContext
      delete navigator.geolocation
      getCurrentPosition.mockReset()
    })

    it('marks her position on the map', async () => {
      getCurrentPosition.mockImplementation((ok) => ok({ coords: { latitude: 42.2345678, longitude: -8.7123456 } }))
      await renderForm()
      await goToStep(2)
      fireEvent.click(screen.getByRole('button', { name: 'Usar mi ubicación' }))
      expect(screen.getByText('Punto marcado en el mapa')).toBeInTheDocument()
      expect(screen.getByText('mapa centrado en 42.234568, -8.712346')).toBeInTheDocument()
    })

    it('explains when she denies the permission', async () => {
      getCurrentPosition.mockImplementation((ok, fail) => fail({ code: 1 }))
      await renderForm()
      await goToStep(2)
      fireEvent.click(screen.getByRole('button', { name: 'Usar mi ubicación' }))
      expect(screen.getByText(/Has denegado el permiso de ubicación/)).toBeInTheDocument()
    })
  })

  it('hides "Usar mi ubicación" when the browser cannot locate her', async () => {
    await renderForm()
    await goToStep(2)
    expect(screen.queryByRole('button', { name: 'Usar mi ubicación' })).toBeNull()
  })

  it('has no zone field: the event takes the device zone', async () => {
    const onSubmit = await renderForm()
    await goToStep(3)
    expect(screen.queryByLabelText('Zona horaria')).toBeNull()
    await goToStep(1)
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    setStart('2999-01-02T09:30')
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ timezone: Intl.DateTimeFormat().resolvedOptions().timeZone }))
  })

  it('says the point is marked, without coordinates, and removes it (T125)', async () => {
    await renderForm({ initial: { ...EMPTY_FORM, latitude: 40.5, longitude: -3.7 } })
    await goToStep(2)
    expect(screen.getByText('Punto marcado en el mapa')).toBeInTheDocument()
    expect(screen.queryByText(/40\.5\d*, -3\.7/)).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Quitar punto' }))
    expect(screen.queryByText('Punto marcado en el mapa')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Quitar punto' })).toBeNull()
  })

  it('each way of organizing sets the community and who signs it, with one tap (T73)', async () => {
    const onSubmit = await renderForm({ communities: [{ id: 'c1', name: 'Asaltamontes Vigo', role: 'OWNER' }] })
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    setStart('2999-01-02T09:30')
    fireEvent.change(screen.getByLabelText('Organiza'), { target: { value: 'as-c1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ communityId: 'c1', hostedByCommunity: true }))
    fireEvent.change(screen.getByLabelText('Organiza'), { target: { value: 'in-c1' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ communityId: 'c1', hostedByCommunity: false }))
    fireEvent.change(screen.getByLabelText('Organiza'), { target: { value: 'self' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ communityId: '', hostedByCommunity: false }))
  })

  it('arrives with the community of the link chosen; with many, all are in the drop-down (T73, T103)', async () => {
    const communities = ['Uno', 'Dos', 'Tres', 'Cuatro', 'Cinco'].map((name, i) => ({ id: `c${i}`, name, role: 'MEMBER' }))
    await renderForm({ communities, initial: { ...EMPTY_FORM, communityId: 'c4' } })
    expect(screen.getByLabelText('Organiza')).toHaveValue('in-c4')
    expect(organizerChoices()).toHaveLength(6)
    expect(screen.queryByRole('button', { name: 'Ver más' })).toBeNull()
  })

  it('says in one line who will see it, from the setting of the community or of her own (T94)', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid', role: 'MEMBER', eventVisibility: 'COMMUNITY' }], myEventVisibility: 'FOLLOWERS' })
    // T103: not in the first step, but at the end of the last one
    expect(screen.queryByTestId('who-sees-setting')).toBeNull()
    await goToStep(3)
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent(/^La ven: tus seguidoras · Cambiar$/)
    organize('in-4')
    // A member cannot open an event of a members-only community: nothing to change
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent(/^La ven: miembros de Trail Madrid$/)
  })

  it('a member may open an event of a members-only community if it allows it (T95)', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid', role: 'MEMBER', eventVisibility: 'COMMUNITY', membersOpenEvents: true }] })
    fireEvent.change(screen.getByLabelText('Organiza'), { target: { value: 'in-4' } })
    await goToStep(3)
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar' }))
    expect(within(screen.getByRole('group', { name: 'Quién la ve' })).getAllByRole('button').map((b) => b.textContent))
      .toEqual(['Todas', 'Miembros'])
  })

  it('«Cambiar» chooses it for this event only, and a captain may open a members-only one (T95, D-076)', async () => {
    const onSubmit = await renderForm({
      communities: [{ id: 'c1', name: 'Trail Vigo', role: 'OWNER', eventVisibility: 'COMMUNITY' }], myEventVisibility: 'FRIENDS',
    })
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    setStart('2999-01-02T09:30')
    await goToStep(3)
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar' }))
    const chips = screen.getByRole('group', { name: 'Quién la ve' })
    expect(within(chips).getAllByRole('button').map((b) => b.textContent)).toEqual(['Todas', 'Seguidoras', 'Amigas'])
    expect(screen.getByRole('link', { name: 'Para todas, en Ajustes' })).toHaveAttribute('href', '/settings/privacy/events')
    fireEvent.click(within(chips).getByRole('button', { name: 'Todas' }))
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent(/^La ven: todas/)
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ visibility: 'PUBLIC', visibilityCustom: true }))

    // Another place to organize it: back to its setting
    organize('in-c1')
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent(/^La ven: miembros de Trail Vigo · Cambiar$/)
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar' }))
    expect(within(screen.getByRole('group', { name: 'Quién la ve' })).getAllByRole('button').map((b) => b.textContent))
      .toEqual(['Todas', 'Miembros'])
  })

  it('has nothing to choose who sees it: no chips, no drop-down (T94, D-075)', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid' }] })
    await goToStep(3)
    expect(screen.queryByRole('button', { name: 'Solo amigas' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Solo miembros' })).not.toBeInTheDocument()
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent('La ven: todas')
  })

  it('editing, offers only what the server allows (T95)', async () => {
    await renderForm({ mode: 'edit', communityName: 'Trail Madrid', initial: { ...EMPTY_FORM, visibility: 'COMMUNITY' },
      visibilityChoices: ['COMMUNITY'] })
    await goToStep(3)
    expect(screen.queryByRole('button', { name: 'Cambiar' })).not.toBeInTheDocument()
    cleanup()
    await renderForm({ mode: 'edit', initial: { ...EMPTY_FORM, visibility: 'FRIENDS' }, visibilityChoices: ['PUBLIC', 'FOLLOWERS', 'FRIENDS'] })
    await goToStep(3)
    fireEvent.click(screen.getByRole('button', { name: 'Cambiar' }))
    expect(within(screen.getByRole('group', { name: 'Quién la ve' })).getAllByRole('button')).toHaveLength(3)
  })

  it('editing, tells the visibility the event has', async () => {
    await renderForm({ mode: 'edit', initial: { ...EMPTY_FORM, visibility: 'FRIENDS' } })
    await goToStep(3)
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent('La ven: tus amigas')
    cleanup()
    await renderForm({ mode: 'edit', communityName: 'Trail Madrid', initial: { ...EMPTY_FORM, visibility: 'COMMUNITY' } })
    await goToStep(3)
    expect(screen.getByTestId('who-sees-setting')).toHaveTextContent('La ven: miembros de Trail Madrid')
  })

  it('editing, says who organizes and does not let her change it (T73)', async () => {
    await renderForm({ mode: 'edit', communityName: 'Trail Madrid', communities: [{ id: 4, name: 'Trail Madrid' }],
      initial: { ...EMPTY_FORM, visibility: 'COMMUNITY', hostedByCommunity: true } })
    expect(screen.queryByLabelText('Organiza')).not.toBeInTheDocument()
    expect(screen.getByText('Organiza: Trail Madrid, en nombre de la comunidad')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Guardar cambios' })).toBeInTheDocument()
  })

  it('first step: the photo, the title, who organizes and the type, in that order (T103)', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid' }] })
    const order = [
      screen.getByRole('button', { name: /foto del punto de encuentro/ }), screen.getByLabelText('Título'),
      screen.getByLabelText('Organiza'), screen.getByRole('group', { name: 'Tipo' }),
    ]
    for (let i = 1; i < order.length; i++) {
      expect(order[i - 1].compareDocumentPosition(order[i]) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    }
    expect(screen.queryByTestId('who-sees-setting')).toBeNull()
  })

  it('opens the map on the city of her profile', async () => {
    session.currentUser.city = 'Vigo'
    session.currentUser.homeZone = null
    locateCity.mockResolvedValue({ latitude: 42.23, longitude: -8.72 })
    try {
      await renderForm()
      await goToStep(2)
      expect(await screen.findByText('mapa abre en 42.23, -8.72', {}, SLOW)).toBeInTheDocument()
    } finally {
      session.currentUser.city = ''
    }
  })

  it('shows the field errors that come from the API', async () => {
    await renderForm({ serverErrors: { title: 'El título ya existe' } })
    expect(screen.getByText('El título ya existe')).toBeInTheDocument()
  })

  describe('in three steps (T64a)', () => {
    it('«Siguiente» checks the step and stays on it while something is wrong', async () => {
      await renderForm({ publishing: true })
      expect(currentStep()).toBe('Qué')
      // No preview while filling it (Yago, PR 430)
      expect(screen.queryByRole('region', { name: 'Vista previa' })).toBeNull()
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      expect(screen.getByText('El título es obligatorio')).toBeInTheDocument()
      expect(currentStep()).toBe('Qué')

      fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Escaleras' } })
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      expect(await screen.findByText('mapa', {}, SLOW)).toBeInTheDocument()
      expect(currentStep()).toBe('Cuándo y dónde')
      fireEvent.change(screen.getByLabelText('Día'), { target: { value: '2999-01-02' } })
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      expect(screen.getByText('Falta la hora')).toBeInTheDocument()
      fireEvent.change(screen.getByLabelText('Hora'), { target: { value: '19:30' } })
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      expect(currentStep()).toBe('Cómo')
    })

    it('the tap that opens the last step does not publish it', async () => {
      // Without terrain, step 3 is still to fill in: «Siguiente» until there
      const onSubmit = await renderForm({
        publishing: true,
        initial: {
          ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', meetingPointName: 'Castrelos', latitude: 42.2, longitude: -8.7,
          distanceKm: '5', level: 'ALL', terrain: '',
        },
      })
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      await screen.findByText('mapa', {}, SLOW)
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      expect(currentStep()).toBe('Cómo')
      expect(onSubmit).not.toHaveBeenCalled()
      expect(screen.getByRole('button', { name: 'Publicar' })).toBeInTheDocument()
    })

    it('complete, only «Publicar» from any step; going back is with the bars (Yago, PR 434)', async () => {
      const onSubmit = await renderForm({
        publishing: true,
        initial: {
          ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', meetingPointName: 'Castrelos', latitude: 42.2, longitude: -8.7,
          distanceKm: '5', level: 'ALL', terrain: 'MIXED',
        },
      })
      expect(currentStep()).toBe('Qué')
      expect(screen.queryByRole('button', { name: 'Siguiente' })).toBeNull()
      fireEvent.click(screen.getByRole('button', { name: 'Paso 3: Cómo' }))
      expect(currentStep()).toBe('Cómo')
      fireEvent.click(screen.getByRole('button', { name: 'Paso 1: Qué' }))
      expect(currentStep()).toBe('Qué')
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).toHaveBeenCalledTimes(1)
    })

    it('with a time and a point, tells her of one near at that time, and still publishes (T78)', async () => {
      getSimilarEventsRequest.mockResolvedValueOnce([{ id: 'e1', title: 'Rodaje del faro' }])
      const onSubmit = await renderForm({
        publishing: true,
        initial: {
          ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', timezone: 'Europe/Madrid', meetingPointName: 'Castrelos',
          latitude: 42.2, longitude: -8.7, distanceKm: '5', level: 'ALL', terrain: 'MIXED',
        },
      })
      await goToStep(2)
      expect(await screen.findByText('Ya hay una quedada cerca a esa hora', {}, SLOW)).toBeInTheDocument()
      expect(screen.getByTestId('card')).toHaveTextContent('Rodaje del faro')
      expect(getSimilarEventsRequest).toHaveBeenCalledWith({ startsAt: '2999-01-02T08:30:00.000Z', latitude: 42.2, longitude: -8.7 })
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).toHaveBeenCalledTimes(1)
    })

    it('editing a published event does not look for similar ones (T78)', async () => {
      getSimilarEventsRequest.mockClear()
      await renderForm({
        mode: 'edit', publishing: false,
        initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', latitude: 42.2, longitude: -8.7 },
      })
      await goToStep(2)
      await new Promise((resolve) => setTimeout(resolve, 700))
      expect(getSimilarEventsRequest).not.toHaveBeenCalled()
    })

    it('«Publicar» takes her back to the step of the first field to fix', async () => {
      const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, startsAt: '2999-01-02T09:30' } })
      await goToStep(3)
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).not.toHaveBeenCalled()
      expect(currentStep()).toBe('Qué')
      expect(screen.getByText('El título es obligatorio')).toBeInTheDocument()
    })

    it('suggests the pace by level, with «Sin ritmo fijo» and «Otro» (D-068)', async () => {
      const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
      await goToStep(3)
      expect(screen.getByText('Ayuda a que sepan si encajan.')).toBeInTheDocument()
      // No level yet: the three ranges
      expect(screen.getByRole('button', { name: '5:00–6:00' })).toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Principiante' }))
      expect(screen.queryByRole('button', { name: '5:00–6:00' })).toBeNull()
      fireEvent.click(screen.getByRole('button', { name: '7:00–8:00' }))
      expect(screen.getByRole('button', { name: '7:00–8:00' })).toHaveAttribute('aria-pressed', 'true')
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ paceMinSPerKm: '420', paceMaxSPerKm: '480' }))

      fireEvent.click(screen.getByRole('button', { name: 'Sin ritmo fijo' }))
      expect(screen.getByRole('button', { name: 'Sin ritmo fijo' })).toHaveAttribute('aria-pressed', 'true')
      expect(screen.queryByLabelText('Ritmo más rápido')).toBeNull()
    })

    it('shows a pace that is not a chip in its two fields (her last one, another level)', async () => {
      await renderForm({ initial: { ...EMPTY_FORM, level: 'BEGINNER', paceMinSPerKm: '330', paceMaxSPerKm: '345' } })
      await goToStep(3)
      expect(screen.getByRole('button', { name: 'Otro' })).toHaveAttribute('aria-pressed', 'true')
      expect(screen.getByLabelText('Ritmo más rápido')).toHaveValue('330')
    })

    it('places: stepper for the distance, «Sin límite» when empty (D-068)', async () => {
      const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
      await goToStep(3)
      expect(screen.getByPlaceholderText('Sin límite')).toHaveValue('')
      fireEvent.click(screen.getByRole('button', { name: 'Más plazas' }))
      fireEvent.click(screen.getByRole('button', { name: 'Más plazas' }))
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ capacity: '11' }))
    })

    it('tells the slot it starts with, from her last event', async () => {
      // The device zone: another zone would say «Hora de …» instead (the CI runs in UTC)
      const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
      const lastEvent = { id: 'e-9', startsAt: '2026-12-01T18:30:00Z', timezone: zone }
      const startsAt = nextSameSlot(lastEvent.startsAt, zone)
      const at = new Date(lastEvent.startsAt)
      const weekday = new Intl.DateTimeFormat('es', { weekday: 'long', timeZone: zone }).format(at)
      const time = new Intl.DateTimeFormat('es', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone: zone }).format(at)
      await renderForm({ lastEvent, initial: { ...EMPTY_FORM, timezone: zone, startsAt } })
      await goToStep(2)
      expect(screen.getByText(`Tu última quedada fue un ${weekday} a las ${time}.`)).toBeInTheDocument()
      fireEvent.change(screen.getByLabelText('Hora'), { target: { value: '20:00' } })
      expect(screen.queryByText(/Tu última quedada/)).toBeNull()
    })

    it('offers the last place and, without a zone, opens the map there (Q-3)', async () => {
      session.currentUser.homeZone = null
      const lastEvent = { id: 'e-9', startsAt: '2026-12-01T18:30:00Z', meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73 }
      await renderForm({ lastEvent })
      await goToStep(2)
      expect(screen.getByText('mapa abre en 42.21, -8.73')).toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: /Último: Castrelos/ }))
      expect(screen.getByRole('combobox', { name: 'Lugar' })).toHaveValue('Castrelos')
      expect(screen.getByLabelText('Ciudad')).toHaveValue('Vigo')
      expect(screen.getByText('Punto marcado en el mapa')).toBeInTheDocument()
      // Already there: the chip goes
      expect(screen.queryByRole('button', { name: /Último:/ })).toBeNull()
    })

    it('never opens the map on the whole country: without any reference it waits for a place (Q-3)', async () => {
      session.currentUser.homeZone = null
      await renderForm()
      fireEvent.click(screen.getByRole('button', { name: 'Paso 2: Cuándo y dónde' }))
      expect(screen.getByText('Busca el sitio o usa tu ubicación para ver el mapa.')).toBeInTheDocument()
      expect(screen.queryByText('mapa')).toBeNull()
    })

    it('opens the map on the zone of the community she chose (Q-3)', async () => {
      locateCity.mockResolvedValue({ latitude: 43.01, longitude: -7.55 })
      await renderForm({ communities: [{ id: 'c1', name: 'Trail Lugo', role: 'MEMBER', city: 'Lugo' }] })
      fireEvent.change(screen.getByLabelText('Organiza'), { target: { value: 'in-c1' } })
      await goToStep(2)
      expect(await screen.findByText('mapa abre en 43.01, -7.55', {}, SLOW)).toBeInTheDocument()
      expect(locateCity).toHaveBeenCalledWith('Lugo', expect.anything())
    })

    it('editing, every step can be opened with the bars and saved, without «Siguiente»', async () => {
      const onSubmit = await renderForm({ mode: 'edit', initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
      expect(screen.getByRole('button', { name: 'Guardar cambios' })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Siguiente' })).toBeNull()
      fireEvent.click(screen.getByRole('button', { name: 'Paso 2: Cuándo y dónde' }))
      expect(await screen.findByText('mapa', {}, SLOW)).toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Paso 3: Cómo' }))
      fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
      expect(onSubmit).toHaveBeenCalled()
    })
  })

  describe('a copy (T64b)', () => {
    const COPY = {
      ...EMPTY_FORM, title: 'Escaleras + trote 25 min', startsAt: '2999-01-05T19:30', timezone: 'Europe/Madrid',
      meetingPointName: 'Castrelos', city: 'Vigo', latitude: 42.21, longitude: -8.73, distanceKm: '6', level: 'BEGINNER', terrain: 'MIXED',
    }
    const renderCopy = async (initial) => {
      const onSubmit = vi.fn()
      render(<MemoryRouter><Harness onSubmit={onSubmit} initial={initial} initialStep={1} /></MemoryRouter>)
      await screen.findByLabelText('Día')
      return onSubmit
    }

    it('opens on its date and publishes from there with one tap', async () => {
      const onSubmit = await renderCopy(COPY)
      expect(currentStep()).toBe('Cuándo y dónde')
      expect(screen.getByLabelText('Hora')).toHaveValue('19:30')
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ title: 'Escaleras + trote 25 min', startsAt: '2999-01-05T19:30' }))
    })

    it('without the day, «Siguiente» and not «Publicar»; once she picks it, «Publicar»', async () => {
      const onSubmit = await renderCopy({ ...COPY, startsAt: 'T19:30' })
      expect(screen.queryByRole('button', { name: 'Publicar' })).toBeNull()
      fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
      expect(onSubmit).not.toHaveBeenCalled()
      expect(currentStep()).toBe('Cuándo y dónde')
      expect(screen.getByText('La fecha de inicio es obligatoria')).toBeInTheDocument()
      fireEvent.change(screen.getByLabelText('Día'), { target: { value: '2999-01-05' } })
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(onSubmit).toHaveBeenCalled()
    })
  })
})

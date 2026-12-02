import { useState } from 'react'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import EventForm from './EventForm.jsx'
import { EMPTY_FORM } from '../utils/eventForm.js'
import { locateCity, searchPlaces } from '../services/places.service.js'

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
const session = vi.hoisted(() => ({ currentUser: { username: 'yo', city: '' } }))
vi.mock('../../auth/hooks/useAuth', () => ({ useAuth: () => session }))

function Harness({ onSubmit, initial = EMPTY_FORM, ...props }) {
  const [values, setValues] = useState(initial)
  return <EventForm values={values} onChange={setValues} onSubmit={() => onSubmit(values)} {...props} />
}

// Most cases are not about publishing: without `publishing` the form does not ask for point, distance, level and terrain
async function renderForm(props = {}) {
  const onSubmit = vi.fn()
  render(<Harness onSubmit={onSubmit} publishing={false} {...props} />)
  await screen.findByText('mapa', {}, SLOW)
  return onSubmit
}

describe('EventForm', () => {
  it('to publish, says what is missing in the order of the form and does not send (Q-4)', async () => {
    const onSubmit = await renderForm({
      publishing: true, initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30', meetingPointName: 'Por definir' },
    })
    expect(screen.getByText('Falta: punto en el mapa, nombre del punto de encuentro, distancia, nivel, terreno')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).not.toHaveBeenCalled()

    fireEvent.click(screen.getByText('mapa'))
    fireEvent.change(screen.getByRole('combobox', { name: 'Lugar' }), { target: { value: 'Castrelos' } })
    fireEvent.change(screen.getByLabelText('Distancia'), { target: { value: '5' } })
    fireEvent.click(screen.getByRole('button', { name: 'Todos los niveles' }))
    expect(screen.getByText('Falta: terreno')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Mixto' }))
    expect(screen.queryByText(/^Falta:/)).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ level: 'ALL', terrain: 'MIXED', distanceKm: '5' }))
  })

  it('explains each type in one line (Q-7) and picks the duration with chips, or another one', async () => {
    const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
    expect(screen.getByText('Cualquiera puede apuntarse')).toBeInTheDocument()
    fireEvent.click(screen.getByLabelText(/Carrera/))
    expect(screen.getByLabelText('Enlace de inscripción')).toBeInTheDocument()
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
    expect(screen.getByRole('heading', { name: /Más detalles/ })).toBeInTheDocument()
    expect(screen.getByLabelText('Desnivel')).toBeVisible()
    expect(screen.getByLabelText('Ruta')).toBeVisible()
    expect(document.querySelector('details')).toBeNull()
  })

  it('checks the pace range and the links', async () => {
    const onSubmit = await renderForm({ initial: { ...EMPTY_FORM, title: 'Rodaje', startsAt: '2999-01-02T09:30' } })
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
    expect(screen.getByRole('radio', { name: /^Yo, por mi cuenta/ })).toBeChecked()
    expect(screen.getByRole('radio', { name: /^Yo, en Asaltamontes Vigo/ })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /^Yo, en Trail Lugo/ })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /Quedada de Asaltamontes Vigo/ })).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: /Quedada de Trail Lugo/ })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Ver más' })).toBeNull() // all four fit
  })

  it('shows her picture on her options and the picture of the community on its own (T73)', async () => {
    session.currentUser.profilePictureUrl = 'https://cdn.example/yo.jpg'
    try {
      await renderForm({ communities: [{ id: 'c1', name: 'Asaltamontes Vigo', role: 'OWNER', imageUrl: 'https://cdn.example/vigo.jpg' }] })
      const sources = [...document.querySelectorAll('.organizer-picker__avatar img')].map((img) => img.getAttribute('src'))
      expect(sources).toEqual(['https://cdn.example/yo.jpg', 'https://cdn.example/vigo.jpg', 'https://cdn.example/yo.jpg'])
    } finally {
      delete session.currentUser.profilePictureUrl
    }
  })

  it('associates every visible label with its field', async () => {
    await renderForm()
    const labels = [...document.querySelectorAll('.input-group > label')]
    expect(labels.length).toBeGreaterThan(5)
    for (const label of labels) {
      const field = label.htmlFor && document.getElementById(label.htmlFor)
      expect(field, label.textContent).toBeTruthy()
      expect(label.control).toBe(field)
    }
  })

  it('shows the API-mirrored errors and does not submit an invalid form', async () => {
    const onSubmit = await renderForm()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(screen.getByText('El título es obligatorio')).toBeInTheDocument()
    expect(screen.getByText('La fecha de inicio es obligatoria')).toBeInTheDocument()
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('submits the typed values and the point picked on the map', async () => {
    const onSubmit = await renderForm()
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: '2999-01-02T09:30' } })
    fireEvent.click(screen.getByText('mapa'))
    expect(screen.getByText('40.50000, -3.70000')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ title: 'Rodaje', latitude: 40.5, longitude: -3.7 }))
  })

  it('suggests places as she types and fills the name, the city and the point with the one she picks', async () => {
    searchPlaces.mockResolvedValue([
      { id: 'W1', name: 'Centro Comercial Vialia', detail: 'Vigo, Galicia, España', city: 'Vigo', latitude: 42.2338, longitude: -8.7114 },
    ])
    const onSubmit = await renderForm()
    const field = screen.getByRole('combobox', { name: 'Lugar' })
    fireEvent.focus(field)
    fireEvent.change(field, { target: { value: 'vialia' } })
    const option = await screen.findByRole('option', { name: /Centro Comercial Vialia/ }, SLOW)
    expect(searchPlaces).toHaveBeenCalledWith('vialia', expect.objectContaining({ near: null }))

    fireEvent.click(option)
    expect(field).toHaveValue('Centro Comercial Vialia')
    expect(screen.getByLabelText('Ciudad')).toHaveValue('Vigo')
    expect(screen.getByText('42.23380, -8.71140')).toBeInTheDocument()
    expect(screen.getByText('mapa centrado en 42.2338, -8.7114')).toBeInTheDocument()
    expect(screen.queryByRole('listbox')).toBeNull()

    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: '2999-01-02T09:30' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({
      meetingPointName: 'Centro Comercial Vialia', city: 'Vigo', latitude: 42.2338, longitude: -8.7114,
    }))
  })

  it('keeps a free-text place, picks with the keyboard and says when nothing is found', async () => {
    searchPlaces.mockResolvedValueOnce([])
    await renderForm()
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
    locateCity.mockResolvedValue({ latitude: 42.23, longitude: -8.72 })
    searchPlaces.mockResolvedValue([])
    try {
      await renderForm()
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
      fireEvent.click(screen.getByRole('button', { name: 'Usar mi ubicación' }))
      expect(screen.getByText('42.23457, -8.71235')).toBeInTheDocument()
      expect(screen.getByText('mapa centrado en 42.234568, -8.712346')).toBeInTheDocument()
    })

    it('explains when she denies the permission', async () => {
      getCurrentPosition.mockImplementation((ok, fail) => fail({ code: 1 }))
      await renderForm()
      fireEvent.click(screen.getByRole('button', { name: 'Usar mi ubicación' }))
      expect(screen.getByText(/Has denegado el permiso de ubicación/)).toBeInTheDocument()
    })
  })

  it('hides "Usar mi ubicación" when the browser cannot locate her', async () => {
    await renderForm()
    expect(screen.queryByRole('button', { name: 'Usar mi ubicación' })).toBeNull()
  })

  it('defaults to the device zone and lets her pick another in «Más detalles» with a search box', async () => {
    const onSubmit = await renderForm()
    const device = Intl.DateTimeFormat().resolvedOptions().timeZone
    const select = screen.getByLabelText('Zona horaria')
    expect(select.value).toBe(device)
    fireEvent.change(screen.getByLabelText('Buscar zona horaria'), { target: { value: 'tokyo' } })
    expect(screen.getByRole('option', { name: 'Asia/Tokyo' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'America/Lima' })).not.toBeInTheDocument()
    fireEvent.change(select, { target: { value: 'Asia/Tokyo' } })
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: '2999-01-02T09:30' } })
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ timezone: 'Asia/Tokyo' }))
  })

  it('removes the point', async () => {
    await renderForm({ initial: { ...EMPTY_FORM, latitude: 40.5, longitude: -3.7 } })
    fireEvent.click(screen.getByRole('button', { name: 'Quitar punto' }))
    expect(screen.queryByText('40.50000, -3.70000')).not.toBeInTheDocument()
  })

  it('each way of organizing sets the community and who signs it, with one tap (T73)', async () => {
    const onSubmit = await renderForm({ communities: [{ id: 'c1', name: 'Asaltamontes Vigo', role: 'OWNER' }] })
    fireEvent.change(screen.getByLabelText('Título'), { target: { value: 'Rodaje' } })
    fireEvent.change(screen.getByLabelText('Empieza'), { target: { value: '2999-01-02T09:30' } })
    fireEvent.click(screen.getByRole('radio', { name: /Quedada de Asaltamontes Vigo/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ communityId: 'c1', hostedByCommunity: true }))
    fireEvent.click(screen.getByRole('radio', { name: /^Yo, en Asaltamontes Vigo/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ communityId: 'c1', hostedByCommunity: false }))
    fireEvent.click(screen.getByRole('radio', { name: /^Yo, por mi cuenta/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    expect(onSubmit).toHaveBeenLastCalledWith(expect.objectContaining({ communityId: '', hostedByCommunity: false }))
  })

  it('arrives with the community of the link chosen, also when it is beyond the first options (T73)', async () => {
    const communities = ['Uno', 'Dos', 'Tres', 'Cuatro', 'Cinco'].map((name, i) => ({ id: `c${i}`, name, role: 'MEMBER' }))
    await renderForm({ communities, initial: { ...EMPTY_FORM, communityId: 'c4' } })
    expect(screen.getByRole('radio', { name: /^Yo, en Cinco/ })).toBeChecked()
  })

  it('with many communities, shows the first options and the rest in a sheet (T73)', async () => {
    const communities = ['Uno', 'Dos', 'Tres', 'Cuatro', 'Cinco'].map((name, i) => ({ id: `c${i}`, name, role: 'MEMBER' }))
    await renderForm({ communities })
    expect(within(screen.getByRole('radiogroup', { name: '¿Quién la organiza?' })).getAllByRole('radio')).toHaveLength(4)
    fireEvent.click(screen.getByRole('button', { name: 'Ver más' }))
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('radio', { name: /^Yo, en Cinco/ }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /^Yo, en Cinco/ })).toBeChecked()
  })

  it('says who will see the event and its exact point, as the visibility changes (T61, D-056)', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid' }] })
    const who = screen.getByTestId('who-sees')
    expect(who).toHaveTextContent('Es pública: cualquiera con cuenta la verá, con el punto exacto. Para que solo la vean las de tu comunidad, organízala en ella.')
    fireEvent.click(screen.getByRole('radio', { name: /^Yo, en Trail Madrid/ }))
    expect(who).toHaveTextContent('Cualquiera con cuenta verá la quedada y el punto exacto.')
    fireEvent.click(screen.getByRole('button', { name: 'Solo miembros' }))
    expect(who).toHaveTextContent('Solo las miembros de Trail Madrid verán la quedada y el punto.')
  })

  it('without communities, or editing her own, does not suggest a community she cannot choose', async () => {
    await renderForm()
    expect(screen.getByTestId('who-sees')).toHaveTextContent(/^Es pública: cualquiera con cuenta la verá, con el punto exacto\.$/)
    cleanup()
    await renderForm({ mode: 'edit', communityName: 'Trail Madrid', initial: { ...EMPTY_FORM, visibility: 'COMMUNITY' } })
    expect(screen.getByTestId('who-sees')).toHaveTextContent('Solo las miembros de Trail Madrid verán la quedada y el punto.')
  })

  it('on her own, she can keep it for her friends; in a community, not (T72)', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid' }] })
    const who = screen.getByTestId('who-sees')
    fireEvent.click(screen.getByRole('button', { name: 'Solo amigas' }))
    expect(screen.getByText('Personas a las que sigues y que te siguen.')).toBeInTheDocument()
    expect(who).toHaveTextContent('Solo tus amigas (os seguís mutuamente) verán la quedada y el punto.')
    fireEvent.click(screen.getByRole('radio', { name: /^Yo, en Trail Madrid/ }))
    expect(screen.queryByRole('button', { name: 'Solo amigas' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Todas' })).toHaveAttribute('aria-pressed', 'true')
    expect(who).toHaveTextContent('Cualquiera con cuenta verá la quedada y el punto exacto.')
  })

  it('offers «Solo amigas» without communities and when editing her own, not when editing a community one', async () => {
    await renderForm()
    expect(screen.getByRole('button', { name: 'Solo amigas' })).toBeInTheDocument()
    cleanup()
    await renderForm({ mode: 'edit', initial: { ...EMPTY_FORM, visibility: 'FRIENDS' } })
    expect(screen.getByRole('button', { name: 'Solo amigas' })).toHaveAttribute('aria-pressed', 'true')
    cleanup()
    await renderForm({ mode: 'edit', communityName: 'Trail Madrid', initial: { ...EMPTY_FORM, visibility: 'COMMUNITY' } })
    expect(screen.queryByRole('button', { name: 'Solo amigas' })).not.toBeInTheDocument()
  })

  it('closing a public one to friends says that whoever is in keeps seeing it (T72)', async () => {
    const original = { ...EMPTY_FORM, visibility: 'PUBLIC' }
    await renderForm({ mode: 'edit', original, initial: original })
    const notice = /Quienes ya se han apuntado o han marcado «Puede que sí» la seguirán viendo/
    expect(screen.queryByText(notice)).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Solo amigas' }))
    expect(screen.getByText(notice)).toBeInTheDocument()
  })

  it('editing, says who organizes and does not let her change it (T73)', async () => {
    await renderForm({ mode: 'edit', communityName: 'Trail Madrid', communities: [{ id: 4, name: 'Trail Madrid' }],
      initial: { ...EMPTY_FORM, visibility: 'COMMUNITY', hostedByCommunity: true } })
    expect(screen.queryByRole('radio', { name: /Trail Madrid/ })).not.toBeInTheDocument()
    expect(screen.getByText('Trail Madrid, en nombre de la comunidad')).toBeInTheDocument()
    expect(screen.getByText(/no se pueden cambiar/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Guardar cambios' })).toBeInTheDocument()
  })

  it('puts who organizes right after the title', async () => {
    await renderForm({ communities: [{ id: 4, name: 'Trail Madrid' }] })
    const organizer = screen.getByRole('radiogroup', { name: '¿Quién la organiza?' })
    expect(screen.getByLabelText('Título').compareDocumentPosition(organizer) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(organizer.compareDocumentPosition(screen.getByLabelText('Tipo')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('opens the map on the city of her profile', async () => {
    session.currentUser.city = 'Vigo'
    locateCity.mockResolvedValue({ latitude: 42.23, longitude: -8.72 })
    try {
      await renderForm()
      expect(await screen.findByText('mapa abre en 42.23, -8.72', {}, SLOW)).toBeInTheDocument()
    } finally {
      session.currentUser.city = ''
    }
  })

  it('shows the field errors that come from the API', async () => {
    await renderForm({ serverErrors: { title: 'El título ya existe' } })
    expect(screen.getByText('El título ya existe')).toBeInTheDocument()
  })
})

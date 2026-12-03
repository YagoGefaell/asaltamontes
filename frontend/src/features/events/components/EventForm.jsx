import { lazy, Suspense, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import OrganizerPicker from './OrganizerPicker.jsx'
import { FaLocationArrow } from 'react-icons/fa'
import Input from '../../../shared/forms/Input.jsx'
import FormError from '../../../shared/forms/FormError.jsx'
import Button from '../../../shared/forms/Button.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import { Chip } from '../../../shared/ui/Chip.jsx'
import ToggleSwitch from '../../../shared/ui/ToggleSwitch.jsx'
import {
  EVENT_LEVELS, EVENT_TERRAINS, EVENT_TYPES, EVENT_TYPE_HINTS, formatPace,
} from '../utils/eventFormat.js'
import {
  CITY_MAX, DESCRIPTION_MAX, DURATION_CHOICES, LINK_MAX, MEETING_POINT_MAX, PACE_CHOICES, TITLE_MAX, browserTimeZone,
  missingToPublish, roundCoordinate, validateEventForm,
} from '../utils/eventForm.js'
import { zoneLabel } from '../utils/timeZones.js'
import { useHomeArea } from '../hooks/useHomeArea.js'
import PlaceAutocomplete from './PlaceAutocomplete.jsx'
import TimeZoneSelect from './TimeZoneSelect.jsx'
import './EventForm.css'

// T94: who sees it, in one short line (the setting is explained where it is changed)
const WHO_SEES = { PUBLIC: 'todas', FOLLOWERS: 'tus seguidoras', FRIENDS: 'tus amigas', COMMUNITY: 'miembros' }
// T95: choosing it for one event
const VISIBILITY_CHIPS = { PUBLIC: 'Todas', FOLLOWERS: 'Seguidoras', FRIENDS: 'Amigas', COMMUNITY: 'Miembros' }

// Below this zoom the map shows a region too wide to rank place suggestions by
const NEAR_MIN_ZOOM = 9

// The browser only gives the position on HTTPS (or localhost)
const canLocate = () => typeof window !== 'undefined' && window.isSecureContext && 'geolocation' in navigator

const LOCATE_ERRORS = {
  1: 'Has denegado el permiso de ubicación. Puedes activarlo en los ajustes del navegador.',
  default: 'No se ha podido obtener tu ubicación. Marca el punto en el mapa.',
}

// "1 h 30" for the duration chips
const durationLabel = (minutes) => {
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  if (!h) return `${m} min`
  return m ? `${h} h ${m}` : `${h} h`
}

// Where each missing code takes her: the first field of its kind in the form (Q-4)
const MISSING_TARGET = {
  meetingPoint: '[data-field="meetingPoint"]',
  meetingPointName: '[data-field="meetingPoint"]',
  distanceKm: '[data-field="distanceKm"]',
  level: '[data-field="level"]',
  terrain: '[data-field="terrain"]',
}

// Leaflet only downloads when the form is opened
const LocationPicker = lazy(() => import('./LocationPicker.jsx'))

/**
 * Create / edit form. Controlled by the page through `values` / `onChange`; the form validates on submit
 * (mirror of the API) and then live. `serverErrors` are the API's field errors (400).
 * `communities` are the ones she belongs to (create mode only; the community of an event cannot change); with the role
 * OWNER or MODERATOR she can also sign it as the community (D-054).
 * `publishing` (T57c): the submit publishes it, so it says what is still missing (Q-4) and takes her to it instead of
 * sending; without it (a published event being edited) it just saves.
 */
export default function EventForm({
  values, onChange, onSubmit, submitting = false, mode = 'create', communities = [], communityName = null, myEventVisibility = 'PUBLIC', visibilityChoices = [],
  original = null, serverErrors = {}, formError = null, submitLabel, publishing = mode === 'create', footer = null,
}) {
  const formRef = useRef(null)
  const timeZone = values.timezone || browserTimeZone()
  const [submitted, setSubmitted] = useState(false)
  // Where the map should fly after a place is picked, and the area she is looking at (to rank suggestions)
  const [mapFocus, setMapFocus] = useState(null)
  const [mapView, setMapView] = useState(null)
  const [locating, setLocating] = useState(false)
  const [locateError, setLocateError] = useState(null)
  const homeArea = useHomeArea()
  const errors = submitted ? { ...serverErrors, ...validateEventForm(values, { timeZone, original }) } : serverErrors
  const set = (patch) => onChange({ ...values, ...patch })
  const field = (name) => ({
    value: values[name],
    onChange: (e) => set({ [name]: e.target.value }),
    error: errors[name],
  })

  const missing = publishing ? missingToPublish(values) : {}
  const missingCodes = Object.keys(missing)

  const handleSubmit = (event) => {
    event.preventDefault()
    setSubmitted(true)
    if (Object.keys(validateEventForm(values, { timeZone, original })).length > 0) return
    if (missingCodes.length > 0) {
      // Not disabled: the button says what is missing and takes her to the first one (Q-4)
      const target = formRef.current?.querySelector(MISSING_TARGET[missingCodes[0]])
      target?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
      target?.querySelector('input, button, select, textarea')?.focus({ preventScroll: true })
      return
    }
    onSubmit()
  }

  const hasPoint = values.latitude != null && values.longitude != null
  // Rank suggestions near her point, the area she zoomed into or, failing that, the city in her profile
  const near = hasPoint
    ? { latitude: values.latitude, longitude: values.longitude }
    : mapView?.zoom >= NEAR_MIN_ZOOM ? mapView : homeArea

  const placePoint = (latitude, longitude) => {
    set({ latitude, longitude })
    setMapFocus({ latitude, longitude })
  }

  const locateMe = () => {
    setLocating(true)
    setLocateError(null)
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setLocating(false)
        placePoint(roundCoordinate(coords.latitude), roundCoordinate(coords.longitude))
      },
      (error) => {
        setLocating(false)
        setLocateError(LOCATE_ERRORS[error.code] || LOCATE_ERRORS.default)
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 },
    )
  }

  const pickPlace = (place) => {
    set({
      meetingPointName: place.name.slice(0, MEETING_POINT_MAX),
      city: place.city ? place.city.slice(0, CITY_MAX) : values.city,
      latitude: place.latitude,
      longitude: place.longitude,
    })
    setMapFocus({ latitude: place.latitude, longitude: place.longitude })
  }
  const otherZone = timeZone !== browserTimeZone()
  const community = communities.find((c) => String(c.id) === values.communityId)
  const customDuration = values.durationMin !== '' && !DURATION_CHOICES.includes(Number(values.durationMin))
  const [otherDuration, setOtherDuration] = useState(customDuration)
  const [choosingVisibility, setChoosingVisibility] = useState(false)

  // T94 (D-075): who sees it follows the setting of the community or of her own. T95 (D-076): she can choose it for this
  // event («Cambiar»), and then a later change of the setting keeps it
  const personal = !(mode === 'create' ? values.communityId : communityName)
  const setting = personal ? (myEventVisibility || 'PUBLIC') : (community?.eventVisibility || 'PUBLIC')
  const visibility = mode === 'edit' || values.visibilityCustom ? values.visibility : setting
  const shownCommunity = mode === 'create' ? community?.name : communityName
  const captain = community && (community.role === 'OWNER' || community.role === 'MODERATOR')
  // Opening an event of a members-only community is up to its captains, unless it lets any member (the server checks it)
  // Editing, the server says what she may choose (visibilityChoices of the event)
  const choices = mode === 'edit' ? visibilityChoices
    : personal ? ['PUBLIC', 'FOLLOWERS', 'FRIENDS']
      : setting === 'COMMUNITY' && !captain && !community?.membersOpenEvents ? ['COMMUNITY'] : ['PUBLIC', 'COMMUNITY']
  const whoSees = (
    <div className="event-form__who-sees">
      <p className="event-form__hint" data-testid="who-sees-setting">
        La ven: {WHO_SEES[visibility] ?? WHO_SEES.PUBLIC}{visibility === 'COMMUNITY' && shownCommunity ? ` de ${shownCommunity}` : ''}
        {choices.length > 1 && !choosingVisibility && (
          <> · <button type="button" className="event-form__inline-link" onClick={() => setChoosingVisibility(true)}>Cambiar</button></>
        )}
      </p>
      {choosingVisibility && (
        <>
          <div className="event-form__chips" role="group" aria-label="Quién la ve">
            {choices.map((value) => (
              <Chip key={value} selected={visibility === value}
                onClick={() => set({ visibility: value, visibilityCustom: true })}>
                {VISIBILITY_CHIPS[value]}
              </Chip>
            ))}
          </div>
          {personal && (
            <p className="event-form__hint">Solo esta quedada. <Link to="/settings/privacy/events">Para todas, en Ajustes</Link></p>
          )}
        </>
      )}
    </div>
  )
  // T73: who organizes is chosen once; editing, it is only told
  const organizedBy = !communityName
    ? 'Yo, por mi cuenta'
    : values.hostedByCommunity ? `${communityName}, en nombre de la comunidad` : `Yo, en ${communityName}`

  return (
    <form className="event-form" onSubmit={handleSubmit} noValidate ref={formRef}>
      <Input label="Título" aria-label="Título" maxLength={TITLE_MAX} placeholder="Ej.: Rodaje suave por la Casa de Campo" {...field('title')} />

      {/* T73 (D-057.2): who organizes, at a glance and with one tap */}
      <fieldset className="event-form__group">
        <legend>¿Quién la organiza?</legend>
        {mode === 'create' && communities.length > 0 ? (
          <OrganizerPicker
            communities={communities}
            values={values}
            // Another place to organize it has another setting: what she chose for the old one does not carry over
            onSelect={(option) => {
              set({ communityId: option.communityId, hostedByCommunity: option.hostedByCommunity, visibilityCustom: false })
              setChoosingVisibility(false)
            }}
          />
        ) : (
          <p className="event-form__organized-by">{organizedBy}</p>
        )}
        {whoSees}
        <FormError message={errors.communityId} />
      </fieldset>


      <fieldset className="event-form__group">
        <legend>Tipo</legend>
        <div className="event-form__types" role="radiogroup" aria-label="Tipo">
          {Object.entries(EVENT_TYPES).map(([value, label]) => (
            <label key={value} className={`event-form__type${values.type === value ? ' event-form__type--on' : ''}`}>
              <input type="radio" name="type" value={value} checked={values.type === value} onChange={() => set({ type: value })} />
              <span>
                <span className="event-form__type-name">{label}</span>
                <span className="event-form__hint">{EVENT_TYPE_HINTS[value]}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>

      <Input type="datetime-local" label="Empieza" aria-label="Empieza" {...field('startsAt')} />
      <p className="event-form__hint">
        Hora local{otherZone ? ` de ${zoneLabel(timeZone)} (la zona de la quedada)` : ` (${zoneLabel(timeZone)})`}.
      </p>

      <fieldset className="event-form__group">
        <legend>Duración aproximada</legend>
        <div className="event-form__chips">
          {DURATION_CHOICES.map((minutes) => (
            <Chip
              key={minutes} selected={!otherDuration && Number(values.durationMin) === minutes}
              onClick={() => { setOtherDuration(false); set({ durationMin: values.durationMin === String(minutes) ? '' : String(minutes) }) }}
            >
              {durationLabel(minutes)}
            </Chip>
          ))}
          <Chip selected={otherDuration} onClick={() => setOtherDuration(!otherDuration)}>Otra</Chip>
        </div>
        {otherDuration && (
          <Input type="number" inputMode="numeric" step="1" min="1" label="Minutos" aria-label="Duración en minutos" {...field('durationMin')} />
        )}
        {errors.durationMin && !otherDuration && <FormError message={errors.durationMin} />}
      </fieldset>
      <fieldset className="event-form__place" data-field="meetingPoint">
        <legend>Punto de encuentro</legend>
        <PlaceAutocomplete
          value={values.meetingPointName}
          onChange={(text) => set({ meetingPointName: text })}
          onPick={pickPlace}
          near={near}
          error={errors.meetingPointName}
          maxLength={MEETING_POINT_MAX}
        />
        <Input label="Ciudad" aria-label="Ciudad" maxLength={CITY_MAX} {...field('city')} />
        <p className="event-form__hint">Elige un lugar de la lista o toca el mapa para marcar el punto. Arrastra la chincheta para ajustarlo.</p>
        {canLocate() && (
          <Button variant="ghost" size="small" className="event-form__locate" onClick={locateMe} loading={locating}>
            <FaLocationArrow aria-hidden="true" /> Usar mi ubicación
          </Button>
        )}
        <FormError message={locateError} />
        <Suspense fallback={<Skeleton height="280px" />}>
          <LocationPicker
            latitude={values.latitude}
            longitude={values.longitude}
            onChange={(latitude, longitude) => set({ latitude, longitude })}
            focus={mapFocus}
            center={homeArea ? [homeArea.latitude, homeArea.longitude] : null}
            onViewChange={setMapView}
          />
        </Suspense>
        {hasPoint && (
          <div className="event-form__point">
            <span>{values.latitude.toFixed(5)}, {values.longitude.toFixed(5)}</span>
            <Button variant="ghost" size="small" onClick={() => set({ latitude: null, longitude: null })}>Quitar punto</Button>
          </div>
        )}
        <FormError message={errors.location} />
      </fieldset>

      <div data-field="distanceKm">
        <Input type="number" inputMode="decimal" step="0.1" min="0" label="Distancia (km)" aria-label="Distancia" {...field('distanceKm')} />
      </div>

      <fieldset className="event-form__group" data-field="level">
        <legend>Nivel</legend>
        <div className="event-form__chips">
          {Object.entries(EVENT_LEVELS).map(([value, label]) => (
            <Chip key={value} selected={values.level === value} onClick={() => set({ level: values.level === value ? '' : value })}>
              {label}
            </Chip>
          ))}
        </div>
      </fieldset>

      <fieldset className="event-form__group" data-field="terrain">
        <legend>Terreno</legend>
        <div className="event-form__chips">
          {Object.entries(EVENT_TERRAINS).map(([value, label]) => (
            <Chip key={value} selected={values.terrain === value} onClick={() => set({ terrain: values.terrain === value ? '' : value })}>
              {label}
            </Chip>
          ))}
        </div>
      </fieldset>

      <fieldset className="event-form__group">
        <legend>Ritmo (opcional, min/km)</legend>
        <div className="event-form__row">
          <Input as="select" label="Más rápido" aria-label="Ritmo más rápido" {...field('paceMinSPerKm')}>
            <option value="">—</option>
            {PACE_CHOICES.map((s) => <option key={s} value={String(s)}>{formatPace(s)}</option>)}
          </Input>
          <Input as="select" label="Más lento" aria-label="Ritmo más lento" {...field('paceMaxSPerKm')}>
            <option value="">—</option>
            {PACE_CHOICES.map((s) => <option key={s} value={String(s)}>{formatPace(s)}</option>)}
          </Input>
        </div>
        <FormError message={errors.pace} />
      </fieldset>

      <Input type="number" inputMode="numeric" step="1" min="1" label="Plazas" aria-label="Plazas" placeholder="Sin límite" {...field('capacity')} />

      <div className="event-form__switch event-form__switch--highlight">
        <div>
          <p className="event-form__switch-title">Nadie se queda atrás</p>
          <p className="event-form__hint">El grupo va al ritmo de la más lenta y se espera en los cruces.</p>
        </div>
        <ToggleSwitch
          as="span" ariaLabel="Nadie se queda atrás" checked={Boolean(values.noOneLeftBehind)}
          onChange={(e) => set({ noOneLeftBehind: e.target.checked })}
        />
      </div>

      {/* Q-2: the optional fields in a visible section, never folded away */}
      <section className="event-form__secondary" aria-labelledby="event-form-more">
        <h2 id="event-form-more" className="event-form__secondary-title">Más detalles <span>· opcional</span></h2>
        <Input type="number" inputMode="numeric" step="1" min="0" label="Desnivel (m+)" aria-label="Desnivel" {...field('elevationGainM')} />
        <Input type="url" inputMode="url" label="Ruta" aria-label="Ruta" maxLength={LINK_MAX} placeholder="Enlace de Strava, Komoot o Wikiloc" {...field('routeUrl')} />
        {values.type === 'RACE' && (
          <Input type="url" inputMode="url" label="Enlace de inscripción" aria-label="Enlace de inscripción" maxLength={LINK_MAX} placeholder="https://…" {...field('externalUrl')} />
        )}
        <Input
          as="textarea" rows={4} label="Descripción" aria-label="Descripción" maxLength={DESCRIPTION_MAX}
          placeholder="Material, qué esperar…" {...field('description')}
        />
        <TimeZoneSelect value={timeZone} onChange={(zone) => set({ timezone: zone })} error={errors.timezone} />
        <p className="event-form__hint">
          La hora pertenece al lugar de la quedada: elige su zona si no es la de tu dispositivo.
        </p>
      </section>

      <FormError message={formError} />
      {missingCodes.length > 0 && (
        <p className="event-form__missing" role="status">Falta: {Object.values(missing).join(', ')}</p>
      )}
      <Button type="submit" loading={submitting}>{submitLabel ?? (mode === 'edit' ? 'Guardar cambios' : 'Publicar')}</Button>
      {footer}
    </form>
  )
}

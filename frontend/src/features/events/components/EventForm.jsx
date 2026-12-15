import { lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { FiRepeat } from 'react-icons/fi'
import { FaLocationArrow } from 'react-icons/fa'
import OrganizerPicker from './OrganizerPicker.jsx'
import { EventIcon, LevelBars } from './EventIcons.jsx'
import Input from '../../../shared/forms/Input.jsx'
import FormError from '../../../shared/forms/FormError.jsx'
import Button from '../../../shared/forms/Button.jsx'
import StepBars from '../../../shared/forms/StepBars.jsx'
import StepActions from '../../../shared/forms/StepActions.jsx'
import Skeleton from '../../../shared/ui/Skeleton.jsx'
import { Chip } from '../../../shared/ui/Chip.jsx'
import NumberStepper from '../../../shared/ui/NumberStepper.jsx'
import ToggleSwitch from '../../../shared/ui/ToggleSwitch.jsx'
import ImageUploader from '../../../shared/ui/ImageUploader.jsx'
import { MEDIA_PURPOSE } from '../../media/services/media.service.js'
import {
  EVENT_LEVELS, EVENT_TERRAINS, EVENT_TYPES, EVENT_TYPE_HINTS, formatPace,
} from '../utils/eventFormat.js'
import {
  CITY_MAX, DESCRIPTION_MAX, DURATION_CHOICES, EVENT_TAGS_MAX, LINK_MAX, MEETING_POINT_MAX, PACE_CHOICES, REGROUP_POINT_MAX, STOP_NOTE_MAX,
  TITLE_MAX, WHAT_TO_BRING_MAX, browserTimeZone, missingToPublish, roundCoordinate, validateEventForm, zonedLocalToIso,
} from '../utils/eventForm.js'
import {
  STEPS, firstStepWith, joinLocal, lastPlaceOf, nextSameSlot, splitLocal, stepOf, suggestedPaces,
} from '../utils/eventFormSteps.js'
import { zoneLabel } from '../utils/timeZones.js'
import { useCityCenter, useHomeArea } from '../hooks/useHomeArea.js'
import { useEventTags } from '../hooks/useEventTags.js'
import PlaceAutocomplete from './PlaceAutocomplete.jsx'
import SimilarEventNotice from './SimilarEventNotice.jsx'
import './EventForm.css'

const STEP_LABELS = STEPS.map((s) => s.label)

// T94: who sees it, in one short line (the setting is explained where it is changed)
const WHO_SEES = { PUBLIC: 'todas', FOLLOWERS: 'tus seguidoras', FRIENDS: 'tus amigas', COMMUNITY: 'miembros' }
// T80: how often it repeats (only when creating it)
const REPEAT_CHIPS = { '': 'No', WEEKLY: 'Cada semana', BIWEEKLY: 'Cada dos semanas' }
// T95: choosing it for one event
const VISIBILITY_CHIPS = { PUBLIC: 'Todas', FOLLOWERS: 'Seguidoras', FRIENDS: 'Amigas', COMMUNITY: 'Miembros' }

const TERRAIN_ICONS = { ROAD: 'road', TRACK: 'track', TRAIL: 'mountain', MIXED: 'mixed' }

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

// Where each missing code or field error takes her once its step is open: the first field of its kind (Q-4)
const FOCUS_TARGET = {
  meetingPoint: '[data-field="meetingPoint"]',
  meetingPointName: '[data-field="meetingPoint"]',
  city: '[data-field="meetingPoint"]',
  location: '[data-field="meetingPoint"]',
  distanceKm: '[data-field="distanceKm"]',
  level: '[data-field="level"]',
  terrain: '[data-field="terrain"]',
  pace: '[data-field="pace"]',
}
const focusTarget = (field) => FOCUS_TARGET[field] ?? `[data-field="${field}"]`

// «Tu última quedada fue un martes a las 19:30.»: the sentence is Spanish, so is the weekday
const lastSlotHint = (iso, timeZone) => {
  const date = new Date(iso)
  const weekday = new Intl.DateTimeFormat('es', { weekday: 'long', timeZone }).format(date)
  const time = new Intl.DateTimeFormat('es', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone }).format(date)
  return `Tu última quedada fue un ${weekday} a las ${time}.`
}

// Leaflet only downloads when the step «Cuándo y dónde» is opened
const LocationPicker = lazy(() => import('./LocationPicker.jsx'))

/**
 * Create / edit form in three steps (T64a, UX-6): what, when and where, how. A bar per step, without names, that can
 * always be tapped, and «Siguiente» fixed at the bottom: nothing announced that she learns by using it (Yago, PR 430).
 * No preview while filling it: the card shows once, when it is published. Controlled by the page through `values` / `onChange`; it validates on «Siguiente» and on
 * submit (mirror of the API) and then live. `serverErrors` are the API's field errors (400).
 * `communities` are the ones she belongs to (create mode only; the community of an event cannot change); with the role
 * OWNER or MODERATOR she can also sign it as the community (D-054).
 * `publishing` (T57c): the submit publishes it, so it says what is still missing (Q-4) and takes her to its step
 * instead of sending; without it (a published event being edited) every step can save.
 * `lastEvent` (creating): her last event, for the «Último: …» place and the hint of the slot it starts with.
 * `initialStep` (T64b): a copy opens on its date.
 * Buttons (Yago, PR 434): with nothing missing, only «Publicar» (or «Guardar cambios»), from any step; otherwise only
 * «Siguiente» until the last step. Going back is done with the bars.
 */
export default function EventForm({
  values, onChange, onSubmit, submitting = false, mode = 'create', communities = [], communityName = null, myEventVisibility = 'PUBLIC', visibilityChoices = [],
  original = null, serverErrors = {}, formError = null, submitLabel, publishing = mode === 'create', footer = null,
  lastEvent = null, initialStep = 0,
}) {
  const formRef = useRef(null)
  const timeZone = values.timezone || browserTimeZone()
  const [step, setStep] = useState(initialStep)
  const [submitted, setSubmitted] = useState(false)
  // The field to scroll to and focus once its step is shown (Q-4)
  const [focusField, setFocusField] = useState(null)
  // Where the map should fly after a place is picked, and the area she is looking at (to rank suggestions)
  const [mapFocus, setMapFocus] = useState(null)
  const [mapView, setMapView] = useState(null)
  const [locating, setLocating] = useState(false)
  const [locateError, setLocateError] = useState(null)
  // T87: the photo of the meeting point is sent once it is uploaded
  const [uploadingPhoto, setUploadingPhoto] = useState(false)
  // T84: the active tags (D-066.6), up to EVENT_TAGS_MAX
  const tagList = useEventTags()
  const errors = submitted ? { ...serverErrors, ...validateEventForm(values, { timeZone, original }) } : serverErrors
  const set = (patch) => onChange({ ...values, ...patch })
  const field = (name) => ({
    value: values[name],
    onChange: (e) => set({ [name]: e.target.value }),
    error: errors[name],
  })

  const missing = publishing ? missingToPublish(values) : {}
  const missingCodes = Object.keys(missing)
  const lastStep = step === STEPS.length - 1
  // Complete (nothing missing, nothing to fix) or a published event being edited: it is sent from any step and
  // «Siguiente» is not needed. Otherwise «Siguiente» until the last step
  const complete = !publishing
    || (missingCodes.length === 0 && Object.keys(validateEventForm(values, { timeZone, original })).length === 0)
  const submitHere = complete || lastStep

  useEffect(() => {
    if (!focusField) return
    const target = formRef.current?.querySelector(focusTarget(focusField))
    target?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
    target?.querySelector('input, button, select, textarea')?.focus({ preventScroll: true })
    setFocusField(null)
  }, [focusField, step])

  const goTo = (index, field = null) => {
    setStep(index)
    if (field) setFocusField(field)
    else formRef.current?.scrollIntoView?.({ block: 'start' })
  }

  const next = () => {
    setSubmitted(true)
    const invalid = Object.keys(validateEventForm(values, { timeZone, original })).filter((name) => stepOf(name) === step)
    if (invalid.length > 0) {
      setFocusField(invalid[0])
      return
    }
    goTo(step + 1)
  }

  const handleSubmit = (event) => {
    event.preventDefault()
    // Enter in a field of an earlier step moves on, as «Siguiente» does
    if (!submitHere) {
      next()
      return
    }
    if (uploadingPhoto) return
    setSubmitted(true)
    const invalid = Object.keys(validateEventForm(values, { timeZone, original }))
    if (invalid.length > 0) {
      const at = firstStepWith(invalid)
      goTo(at, invalid.find((name) => stepOf(name) === at))
      return
    }
    if (missingCodes.length > 0) {
      // Not disabled: the button says what is missing and takes her to the first one, in its step (Q-4)
      goTo(stepOf(missingCodes[0]), missingCodes[0])
      return
    }
    onSubmit()
  }

  // ---------- who organizes and who sees it ----------
  const community = communities.find((c) => String(c.id) === values.communityId)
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

  // ---------- when ----------
  const [startDate, startTime] = splitLocal(values.startsAt)
  const otherZone = timeZone !== browserTimeZone()
  const customDuration = values.durationMin !== '' && !DURATION_CHOICES.includes(Number(values.durationMin))
  const [otherChosen, setOtherDuration] = useState(false)
  // A duration that is not a chip (her last one, an old event) shows in its field
  const otherDuration = otherChosen || customDuration
  const lastSlot = useMemo(
    () => (lastEvent?.startsAt ? nextSameSlot(lastEvent.startsAt, lastEvent.timezone || timeZone) : ''),
    [lastEvent, timeZone],
  )
  let whenHint = null
  if (otherZone) whenHint = `Hora de ${zoneLabel(timeZone)} (la zona de la quedada).`
  else if (lastSlot && values.startsAt === lastSlot) whenHint = lastSlotHint(lastEvent.startsAt, timeZone)

  // ---------- where ----------
  const hasPoint = values.latitude != null && values.longitude != null
  const lastPlace = lastPlaceOf(lastEvent)
  const homeArea = useHomeArea()
  const communityArea = useCityCenter(mode === 'create' ? community?.city : null)
  // Q-3: the map opens on the zone of the community she chose or on her own, then where she met last; never on the
  // whole country. While those are being located, a skeleton; without any, the map waits for a place or her position
  const areas = community?.city ? [communityArea, homeArea] : [homeArea]
  const area = areas.find(Boolean) ?? (lastPlace && { latitude: lastPlace.latitude, longitude: lastPlace.longitude })
  const locatingArea = !area && areas.some((a) => a === undefined)
  // Rank suggestions near her point, the area she zoomed into or, failing that, the zone the map opened on
  const near = hasPoint
    ? { latitude: values.latitude, longitude: values.longitude }
    : mapView?.zoom >= NEAR_MIN_ZOOM ? mapView : area || null
  const atLastPlace = lastPlace && hasPoint && values.latitude === lastPlace.latitude && values.longitude === lastPlace.longitude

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

  // ---------- how: pace (D-068) ----------
  const paces = suggestedPaces(values.level)
  const hasPace = values.paceMinSPerKm !== '' || values.paceMaxSPerKm !== ''
  const isSuggested = ([min, max]) => values.paceMinSPerKm === String(min) && values.paceMaxSPerKm === String(max)
  const [paceMode, setPaceMode] = useState(null) // 'none' | 'other' once she taps one of those chips
  // A pace that is not one of the chips (her last one, another level) shows in the two fields
  const otherPace = paceMode === 'other' || (hasPace && !paces.some(isSuggested))
  const choosePace = ([min, max]) => {
    setPaceMode(null)
    set(isSuggested([min, max]) ? { paceMinSPerKm: '', paceMaxSPerKm: '' } : { paceMinSPerKm: String(min), paceMaxSPerKm: String(max) })
  }

  const stepMissing = missingCodes.filter((code) => lastStep || (submitted && stepOf(code) === step))

  return (
    <form className="event-form" onSubmit={handleSubmit} noValidate ref={formRef}>
      {/* UX-6: one bar per step, no names on screen (the screen reader has them); every one can be opened */}
      <StepBars steps={STEP_LABELS} current={step} onSelect={goTo} />

      {step === 0 && (
        <>
          <div data-field="title">
            <Input label="Título" aria-label="Título" maxLength={TITLE_MAX} placeholder="Ej.: Escaleras + trote 25 min" {...field('title')} />
          </div>

          {/* T73 (D-057.2): who organizes, at a glance and with one tap */}
          <fieldset className="event-form__group" data-field="communityId">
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

        </>
      )}

      {step === 1 && (
        <>
          <div className="event-form__group" data-field="startsAt">
            <div className="event-form__when">
              <Input type="date" label="Día" aria-label="Día" value={startDate} onChange={(e) => set({ startsAt: joinLocal(e.target.value, startTime) })} />
              <Input type="time" label="Hora" aria-label="Hora" value={startTime} onChange={(e) => set({ startsAt: joinLocal(startDate, e.target.value) })} />
            </div>
            <FormError message={errors.startsAt} />
            {whenHint && <p className="event-form__hint">{whenHint}</p>}
          </div>

          {/* T80 (D-065): a series is chosen once, when it is created */}
          {mode === 'create' && (
            <fieldset className="event-form__group" data-field="repeat">
              <legend>Se repite</legend>
              <div className="event-form__chips" role="group" aria-label="Se repite">
                {Object.entries(REPEAT_CHIPS).map(([value, label]) => (
                  <Chip key={value || 'no'} selected={(values.repeat || '') === value} onClick={() => set({ repeat: value })}>
                    {label}
                  </Chip>
                ))}
              </div>
            </fieldset>
          )}

          <fieldset className="event-form__group" data-field="durationMin">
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
              <Chip selected={otherDuration} onClick={() => setOtherDuration(!otherChosen)}>Otra</Chip>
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
          {(canLocate() || (lastPlace && !atLastPlace)) && (
            <div className="event-form__chips">
              {canLocate() && (
                <Chip className="event-form__chip" onClick={locateMe} disabled={locating}>
                  <FaLocationArrow aria-hidden="true" /> {locating ? 'Buscando…' : 'Usar mi ubicación'}
                </Chip>
              )}
              {lastPlace && !atLastPlace && (
                <Chip className="event-form__chip" onClick={() => pickPlace({ ...lastPlace, name: lastPlace.meetingPointName })}>
                  <FiRepeat aria-hidden="true" /> Último: {lastPlace.meetingPointName || lastPlace.city || 'el de antes'}
                </Chip>
              )}
            </div>
          )}
          <FormError message={locateError} />
          <Input label="Ciudad" aria-label="Ciudad" maxLength={CITY_MAX} {...field('city')} />
          {hasPoint || area ? (
            <>
              <Suspense fallback={<Skeleton height="280px" />}>
                <LocationPicker
                  latitude={values.latitude}
                  longitude={values.longitude}
                  onChange={(latitude, longitude) => set({ latitude, longitude })}
                  focus={mapFocus}
                  center={area ? [area.latitude, area.longitude] : null}
                  onViewChange={setMapView}
                />
              </Suspense>
              <p className="event-form__hint">Toca el mapa para marcar el punto y arrastra la chincheta para afinarlo.</p>
            </>
          ) : locatingArea ? (
            <Skeleton height="280px" />
          ) : (
            <p className="event-form__hint">Busca el sitio o usa tu ubicación para ver el mapa.</p>
          )}
          {hasPoint && (
            <div className="event-form__point">
              <span>{values.latitude.toFixed(5)}, {values.longitude.toFixed(5)}</span>
              <Button variant="ghost" size="small" onClick={() => set({ latitude: null, longitude: null })}>Quitar punto</Button>
            </div>
          )}
          <FormError message={errors.location} />
        </fieldset>
        {/* T78: another one close to that time and place; only a notice, publishing stays as it is */}
        {publishing && (
          <SimilarEventNotice startsAt={zonedLocalToIso(values.startsAt, timeZone)} latitude={values.latitude} longitude={values.longitude} />
        )}
        </>
      )}

      {step === 2 && (
        <>
          <div data-field="distanceKm">
            <NumberStepper
              label="Distancia" aria-label="Distancia" unit="km" placeholder="Ej.: 5 km" inputMode="decimal" min={1} start={5} max={9999}
              value={values.distanceKm} onChange={(distanceKm) => set({ distanceKm })} error={errors.distanceKm}
            />
          </div>

          <fieldset className="event-form__group" data-field="level">
            <legend>Nivel</legend>
            <div className="event-form__chips">
              {Object.entries(EVENT_LEVELS).map(([value, label]) => (
                <Chip key={value} className="event-form__chip" selected={values.level === value}
                  onClick={() => set({ level: values.level === value ? '' : value })}>
                  <LevelBars level={value} />{label}
                </Chip>
              ))}
            </div>
          </fieldset>

          <fieldset className="event-form__group" data-field="terrain">
            <legend>Terreno</legend>
            <div className="event-form__chips">
              {Object.entries(EVENT_TERRAINS).map(([value, label]) => (
                <Chip key={value} className="event-form__chip" selected={values.terrain === value}
                  onClick={() => set({ terrain: values.terrain === value ? '' : value })}>
                  <EventIcon name={TERRAIN_ICONS[value]} />{label}
                </Chip>
              ))}
            </div>
          </fieldset>

          {/* D-068: optional, suggested by the level, never a warning */}
          <fieldset className="event-form__group" data-field="pace">
            <legend>Ritmo <span className="event-form__optional">· opcional</span></legend>
            <div className="event-form__chips">
              {paces.map(([min, max]) => (
                <Chip key={min} selected={!otherPace && isSuggested([min, max])} onClick={() => choosePace([min, max])}>
                  {formatPace(min)}–{formatPace(max)}
                </Chip>
              ))}
              <Chip selected={paceMode === 'none' && !hasPace}
                onClick={() => { setPaceMode('none'); set({ paceMinSPerKm: '', paceMaxSPerKm: '' }) }}>
                Sin ritmo fijo
              </Chip>
              <Chip selected={otherPace} onClick={() => setPaceMode(otherPace ? null : 'other')}>Otro</Chip>
            </div>
            {otherPace && (
              <div className="event-form__row">
                <Input as="select" label="Más rápido (min/km)" aria-label="Ritmo más rápido" {...field('paceMinSPerKm')}>
                  <option value="">—</option>
                  {PACE_CHOICES.map((s) => <option key={s} value={String(s)}>{formatPace(s)}</option>)}
                </Input>
                <Input as="select" label="Más lento (min/km)" aria-label="Ritmo más lento" {...field('paceMaxSPerKm')}>
                  <option value="">—</option>
                  {PACE_CHOICES.map((s) => <option key={s} value={String(s)}>{formatPace(s)}</option>)}
                </Input>
              </div>
            )}
            <p className="event-form__hint">Ayuda a que sepan si encajan.</p>
            <FormError message={errors.pace} />
          </fieldset>

          <div data-field="capacity">
            <NumberStepper
              label="Plazas" aria-label="Plazas" emptyLabel="Sin límite" min={1} start={10} max={500}
              value={values.capacity} onChange={(capacity) => set({ capacity })} error={errors.capacity}
            />
          </div>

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
            {tagList.length > 0 && (
              <fieldset className="event-form__group" data-field="tags">
                <legend>Etiquetas <span className="event-form__optional">· hasta {EVENT_TAGS_MAX}</span></legend>
                <div className="event-form__chips">
                  {tagList.map((tag) => {
                    const chosen = (values.tags ?? []).includes(tag.slug)
                    return (
                      <Chip key={tag.slug} selected={chosen} disabled={!chosen && (values.tags ?? []).length >= EVENT_TAGS_MAX}
                        onClick={() => set({ tags: chosen ? values.tags.filter((slug) => slug !== tag.slug) : [...(values.tags ?? []), tag.slug] })}>
                        {tag.name}
                      </Chip>
                    )
                  })}
                </div>
                <FormError message={errors.tags} />
              </fieldset>
            )}
            <div data-field="elevationGainM">
              <Input type="number" inputMode="numeric" step="1" min="0" label="Desnivel (m+)" aria-label="Desnivel" {...field('elevationGainM')} />
            </div>
            <div data-field="routeUrl">
              <Input type="url" inputMode="url" label="Ruta" aria-label="Ruta" maxLength={LINK_MAX} placeholder="Enlace de Strava, Komoot o Wikiloc" {...field('routeUrl')} />
            </div>
            {values.type === 'RACE' && (
              <div data-field="externalUrl">
                <Input type="url" inputMode="url" label="Enlace de inscripción" aria-label="Enlace de inscripción" maxLength={LINK_MAX} placeholder="https://…" {...field('externalUrl')} />
              </div>
            )}
            {/* T87 (D-067.1): «Qué saber», for whoever comes for the first time */}
            <fieldset className="event-form__group" data-field="meetingPointPhotoMediaId">
              <legend>Foto del punto de encuentro</legend>
              <ImageUploader
                value={values.meetingPointPhotoUrl}
                onChange={(url, mediaId) => set({ meetingPointPhotoUrl: url || '', meetingPointPhotoMediaId: mediaId || null })}
                onUploadingChange={setUploadingPhoto}
                purpose={MEDIA_PURPOSE.EVENT_IMAGE}
                shape="wide"
                label="Foto del punto de encuentro"
                chooseLabel="Añadir foto del punto"
                changeLabel="Cambiar foto"
                disabled={submitting}
              />
              <FormError message={errors.meetingPointPhotoMediaId} />
            </fieldset>
            <div data-field="whatToBring">
              <Input
                as="textarea" rows={2} label="Qué llevar" aria-label="Qué llevar" maxLength={WHAT_TO_BRING_MAX}
                placeholder="Ej.: agua, frontal y chubasquero" {...field('whatToBring')}
              />
            </div>
            <div className="event-form__group" data-field="stopNote">
              <div className="event-form__switch">
                <div>
                  <p className="event-form__switch-title">Hay parada</p>
                </div>
                <ToggleSwitch
                  as="span" ariaLabel="Hay parada" checked={Boolean(values.hasStop)}
                  onChange={(e) => set({ hasStop: e.target.checked })}
                />
              </div>
              {values.hasStop && (
                <Input label="Qué parada" aria-label="Qué parada" maxLength={STOP_NOTE_MAX} placeholder="Ej.: café al final" {...field('stopNote')} />
              )}
            </div>
            <div data-field="regroupPoint">
              <Input
                label="Dónde se reagrupa" aria-label="Dónde se reagrupa" maxLength={REGROUP_POINT_MAX}
                placeholder="Ej.: en cada cruce y en la fuente" {...field('regroupPoint')}
              />
            </div>
            <div data-field="description">
              <Input
                as="textarea" rows={4} label="Descripción" aria-label="Descripción" maxLength={DESCRIPTION_MAX}
                placeholder="Material, qué esperar…" {...field('description')}
              />
            </div>
          </section>
        </>
      )}

      <StepActions>
        <FormError message={formError} />
        {stepMissing.length > 0 && (
          <p className="event-form__missing" role="status">
            Falta: {stepMissing.map((code) => missing[code]).join(', ')}
          </p>
        )}
        {/* Different keys: if React reused the «Siguiente» button as the submit one, the browser would submit the form
            with the same tap that opens the last step */}
        {submitHere ? (
          <Button key="submit" type="submit" loading={submitting} disabled={uploadingPhoto}>{submitLabel ?? (mode === 'edit' ? 'Guardar cambios' : 'Publicar')}</Button>
        ) : (
          <Button key="next" type="button" onClick={next}>Siguiente</Button>
        )}
        {footer}
      </StepActions>
    </form>
  )
}

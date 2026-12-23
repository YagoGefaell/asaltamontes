import { useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import EventForm from '../../features/events/components/EventForm.jsx'
import { useEvent } from '../../features/events/hooks/useEvent.js'
import {
  createEventRequest, getEventRequest, getMyLastEventRequest, publishEventRequest, updateEventRequest,
} from '../../features/events/services/events.service.js'
import {
  EMPTY_FORM, formFromEvent, toCreatePayload, toUpdatePayload, validateEventForm,
} from '../../features/events/utils/eventForm.js'
import { copyValues, defaultValues } from '../../features/events/utils/eventFormSteps.js'
import { useAuth } from '../../features/auth/hooks/useAuth'
import { getEventCommunitiesRequest } from '../../features/communities/services/communities.service.js'
import { useUserProfile } from '../../features/users/hooks/useUserProfile'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import Button from '../../shared/forms/Button.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import './EventDetail.css'
import useBack from '../../shared/hooks/useBack'
import { useTranslation } from 'react-i18next'
import i18n from '../../i18n/index.js'

/** `beforeLeave` (T57c, D-053.4) runs before going back: it saves what she wrote as a draft. */
function Header({ title, beforeLeave, fallback = '/events' }) {
  const { t } = useTranslation()
  const goBack = useBack(fallback)
  const [leaving, setLeaving] = useState(false)
  const onBack = async () => {
    if (leaving) return
    setLeaving(true)
    try {
      await beforeLeave?.()
    } catch {
      // Leaving never fails: a draft that could not be saved is only lost text
    }
    goBack()
  }
  return (
    <PageHeader title={title} onBack={onBack} backLabel={t('events.back')} />
  )
}

// Field errors of the API's 400 ({ field: message }) that the form knows how to show
function fieldErrors(error) {
  const known = ['title', 'description', 'type', 'startsAt', 'endsAt', 'meetingPointName', 'city', 'distanceKm',
    'elevationGainM', 'capacity', 'timezone', 'durationMin', 'routeUrl', 'externalUrl']
  return Object.fromEntries(Object.entries(error?.errors ?? {}).filter(([key]) => known.includes(key)))
}

// A draft can be kept once it has what the API needs to create one: a title and a valid future start
const canKeepDraft = (values) => Object.keys(validateEventForm(values)).length === 0


/** Shared by both modes: sends the request and reports the outcome. */
function useSave(save, onDone) {
  const [submitting, setSubmitting] = useState(false)
  const [serverErrors, setServerErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const submit = async () => {
    setSubmitting(true)
    setServerErrors({})
    setFormError(null)
    try {
      onDone(await save())
    } catch (error) {
      const errors = fieldErrors(error)
      setServerErrors(errors)
      // Without a field to blame (403, 409, past start…), say it above the button
      if (Object.keys(errors).length === 0) setFormError(error.message)
    } finally {
      setSubmitting(false)
    }
  }
  return { submitting, serverErrors, formError, submit }
}

// T64a (UX-8): the event opens with the final card and «Compartir por WhatsApp» on top, the first time
const PUBLISHED = { published: true }

/**
 * Fills what she has not touched yet with the values a new event starts with (T64a). `touched` are the fields she has
 * changed; the community of a link (`?community=`) is not replaced either.
 */
function withDefaults(values, defaults, touched, fromLink) {
  const next = { ...values }
  for (const [key, value] of Object.entries(defaults)) {
    if (touched.has(key)) continue
    if ((key === 'communityId' || key === 'hostedByCommunity') && (fromLink || touched.has('communityId'))) continue
    next[key] = value
  }
  return next
}

// T64b: «Duplicar» (?duplicate=<id>) opens on the date, the only thing to choose
const COPY_STEP = 1

function CreateEvent() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const fromLink = searchParams.get('community') ?? ''
  const copyId = searchParams.get('duplicate')
  const [values, setValues] = useState({ ...EMPTY_FORM, communityId: fromLink })
  // A copy shows the form once its event is loaded, so it never flashes the empty one
  const [copy, setCopy] = useState(copyId ? 'loading' : null)
  const [communities, setCommunities] = useState([])
  const [lastEvent, setLastEvent] = useState(null)
  // T94: who sees her personal events, to tell it in the form
  const { userProfile } = useUserProfile()
  const { currentUser } = useAuth()
  const username = currentUser?.username
  const [loadError, setLoadError] = useState(null)
  const done = useRef(false)
  const touched = useRef(new Set())

  const change = (next) => {
    setValues((prev) => {
      for (const key of Object.keys(next)) if (next[key] !== prev[key]) touched.current.add(key)
      return next
    })
  }

  useEffect(() => {
    let active = true
    const mine = getEventCommunitiesRequest()
      .then((list) => {
        if (!active) return list
        setCommunities(list)
        // A community id in the link only counts if she can organize in it
        setValues((prev) => (list.some((c) => String(c.id) === prev.communityId) ? prev : { ...prev, communityId: '' }))
        return list
      })
      .catch(() => {
        if (active) setLoadError(i18n.t('eventEditor.communitiesError'))
        return []
      })
    // Without her last event the form just starts empty. A copy does not need it: it brings its own slot and point
    const last = username && !copyId ? getMyLastEventRequest(username).catch(() => null) : Promise.resolve(null)
    const source = copyId ? getEventRequest(copyId).catch(() => null) : Promise.resolve(null)
    Promise.all([mine, last, source]).then(([list, event, copied]) => {
      if (!active) return
      if (copied) {
        setValues(copyValues(copied, { communities: list }))
        setCopy('ready')
        return
      }
      // Without the event to copy, a new one as usual
      if (copyId) setCopy('failed')
      setLastEvent(event)
      const linked = list.some((c) => String(c.id) === fromLink)
      setValues((prev) => withDefaults(prev, defaultValues({ lastEvent: event, communities: list }), touched.current, linked))
    })
    return () => {
      active = false
    }
  }, [username, fromLink, copyId])

  const { submitting, serverErrors, formError, submit } = useSave(
    () => createEventRequest({ ...toCreatePayload(values), publish: true }),
    (event) => {
      done.current = true
      navigate(`/events/${event.id}`, { replace: true, state: PUBLISHED })
    },
  )

  // D-053.4: no «Guardar borrador» button; leaving with something worth keeping saves it as a draft
  const keepDraft = async () => {
    if (done.current || submitting || !canKeepDraft(values)) return
    done.current = true
    // A series is published when it is created (T80a): the draft is a single one
    await createEventRequest({ ...toCreatePayload(values), repeat: undefined, publish: false })
  }

  return (
    <div className="event-detail event-editor">
      <Header title={t('eventEditor.create')} beforeLeave={keepDraft} />
      {copy === 'loading' ? (
        <div className="event-detail--loading">
          <Skeleton height="2rem" />
          <Skeleton height="12rem" />
        </div>
      ) : (
        <EventForm
          myEventVisibility={userProfile?.eventVisibility}
          values={values}
          onChange={change}
          onSubmit={submit}
          submitting={submitting}
          communities={communities}
          lastEvent={lastEvent}
          serverErrors={serverErrors}
          formError={formError || loadError || (copy === 'failed' ? t('eventEditor.copyError') : null)}
          initialStep={copy === 'ready' ? COPY_STEP : 0}
        />
      )}
    </div>
  )
}

/** `onLeaveRef` gets the function that saves a draft's changes when she goes back (D-053.4). */
function EditForm({ event, onLeaveRef }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [original] = useState(() => formFromEvent(event))
  const [values, setValues] = useState(original)
  const isDraft = event.status === 'DRAFT'
  const saved = useRef(false)

  const { submitting, serverErrors, formError, submit } = useSave(
    async () => {
      const changes = toUpdatePayload(values, original)
      let result = Object.keys(changes).length > 0 ? await updateEventRequest(event.id, changes) : event
      saved.current = true
      // A draft is saved and published in one go; if something is still missing the changes stay in the draft
      if (isDraft) result = await publishEventRequest(event.id)
      return result
    },
    () => {
      navigate(`/events/${event.id}`, { replace: true, state: isDraft ? PUBLISHED : undefined })
    },
  )

  // Only a draft keeps her changes on the way out: a published event changes only when she saves it
  useEffect(() => {
    onLeaveRef.current = isDraft
      ? async () => {
        const changes = toUpdatePayload(values, original)
        if (saved.current || submitting || Object.keys(changes).length === 0 || Object.keys(validateEventForm(values, { original })).length > 0) return
        saved.current = true
        await updateEventRequest(event.id, changes)
      }
      : null
  }, [isDraft, values, original, submitting, event.id, onLeaveRef])

  return (
    <EventForm
      mode="edit"
      values={values}
      onChange={setValues}
      onSubmit={submit}
      submitting={submitting}
      original={original}
      communityName={event.communityName}
      visibilityChoices={event.visibilityChoices ?? []}
      serverErrors={serverErrors}
      formError={formError}
      publishing={isDraft}
      submitLabel={isDraft ? t('eventEditor.saveAndPublish') : undefined}
    />
  )
}

function EditEvent({ id }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { event, loading, error, refetch } = useEvent(id)
  const onLeaveRef = useRef(null)

  if (loading) {
    return (
      <div className="event-detail event-detail--loading">
        <Skeleton height="2rem" />
        <Skeleton height="12rem" />
      </div>
    )
  }

  let body
  if (error || !event) {
    body = (
      <EmptyState
        title={t('offline.event')}
        description={error || t('eventDetail.notFound')}
        action={<Button variant="outline" onClick={refetch}>{t('offline.retry')}</Button>}
      />
    )
  } else if (!event.canEdit || event.status === 'CANCELLED') {
    body = (
      <EmptyState
        title={event.status === 'CANCELLED' ? t('eventEditor.cancelled') : t('eventEditor.forbidden')}
        description={event.status === 'CANCELLED' ? t('eventEditor.cancelledText') : t('eventEditor.forbiddenText')}
        action={<Button variant="outline" onClick={() => navigate(`/events/${id}`)}>{t('eventEditor.seeEvent')}</Button>}
      />
    )
  } else {
    body = <EditForm event={event} onLeaveRef={onLeaveRef} />
  }

  return (
    <div className="event-detail event-editor">
      <Header
        title={event?.status === 'DRAFT' ? t('eventEditor.editDraft') : t('eventDetail.edit')}
        beforeLeave={() => onLeaveRef.current?.()}
        // T71: without a screen before, the detail of this event
        fallback={`/events/${id}`}
      />
      {body}
    </div>
  )
}

/** /events/new and /events/:id/edit */
export default function EventEditor() {
  const { id } = useParams()
  // A new search (another copy, or a blank one from «+ Crear») starts the form again
  const { search } = useLocation()
  return id ? <EditEvent id={id} /> : <CreateEvent key={search} />
}

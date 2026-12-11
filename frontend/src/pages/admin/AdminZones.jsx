import { useState } from 'react'
import { useAdminZoneRequests, useAdminZones } from '../../features/admin/hooks/useAdminZones.js'
import {
  createZoneRequest,
  deleteZoneRequest,
  resolveZoneRequest,
  updateZoneRequest,
} from '../../features/admin/services/zones.service.js'
import { formatDate } from '../../features/admin/utils/inviteLabels.js'
import PlaceAutocomplete from '../../features/events/components/PlaceAutocomplete.jsx'
import Button from '../../shared/forms/Button.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import Input from '../../shared/forms/Input.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import EmptyNote from '../../shared/ui/EmptyNote.jsx'
import LoadMore from '../../shared/ui/LoadMore'
import SectionCard from '../../shared/ui/SectionCard.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'

const EMPTY = { name: '', centerLat: '', centerLng: '', radiusKm: '', country: 'ES', active: true }
const communitiesLabel = (n) => `${n} ${n === 1 ? 'comunidad' : 'comunidades'}`

const toForm = (zone) => ({
  name: zone.name,
  centerLat: String(zone.centerLat),
  centerLng: String(zone.centerLng),
  radiusKm: String(zone.radiusKm),
  country: zone.country,
  active: zone.active,
})

// Decimal commas are accepted (Spanish keyboards)
const number = (text) => Number(String(text).trim().replace(',', '.'))
// Four decimals (about 10 m) are plenty for the centre of a zone
const coordinate = (value) => String(Number(value.toFixed(4)))

const toBody = (form) => ({
  name: form.name.trim(),
  centerLat: number(form.centerLat),
  centerLng: number(form.centerLng),
  radiusKm: number(form.radiusKm),
  country: form.country.trim().toUpperCase(),
  active: form.active,
})

function saveError(err) {
  if (err.status === 409) return 'Ya existe una zona con ese nombre.'
  if (err.status === 400) return err.message || 'Revisa los datos de la zona.'
  return 'No se ha podido guardar. Inténtalo de nuevo.'
}

/** Name, centre, radius and country of a zone; also whether it is offered to new communities. */
function ZoneForm({ initial, submitLabel, onSubmit, onCancel, children }) {
  const [form, setForm] = useState(initial)
  const [place, setPlace] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const set = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }))
  const prefix = onCancel ? 'edit' : 'new'
  // The found place fills the centre and the country, and the name only if it is still empty
  const pickPlace = (found) => {
    setPlace(found.name)
    setForm((current) => ({
      ...current,
      name: current.name.trim() ? current.name : found.name.slice(0, 80),
      centerLat: coordinate(found.latitude),
      centerLng: coordinate(found.longitude),
      country: found.country || current.country,
    }))
  }
  const lat = number(form.centerLat)
  const lng = number(form.centerLng)
  const near = form.centerLat !== '' && form.centerLng !== '' && Number.isFinite(lat) && Number.isFinite(lng)
    ? { latitude: lat, longitude: lng } : null
  const complete = form.name.trim() && form.centerLat !== '' && form.centerLng !== '' && form.radiusKm !== '' && form.country.trim()

  const submit = async (event) => {
    event.preventDefault()
    if (!complete || busy) return
    setBusy(true)
    setError('')
    try {
      await onSubmit(toBody(form))
      if (!onCancel) {
        setForm(EMPTY)
        setPlace('')
      }
    } catch (err) {
      setError(saveError(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="admin-zone__form" onSubmit={submit}>
      <PlaceAutocomplete id={`${prefix}-zone-place`} value={place} onChange={setPlace} onPick={pickPlace} near={near}
        label="Buscar lugar" ariaLabel="Buscar lugar" placeholder="Ciudad o comarca"
        errorText="No se ha podido buscar. Escribe las coordenadas." emptyText="Sin resultados. Escribe las coordenadas." />
      <Input id={`${prefix}-zone-name`} label="Nombre" value={form.name} maxLength={80} onChange={set('name')} />
      <div className="admin-zone__pair">
        <Input id={`${prefix}-zone-lat`} label="Latitud" inputMode="decimal" value={form.centerLat} onChange={set('centerLat')} />
        <Input id={`${prefix}-zone-lng`} label="Longitud" inputMode="decimal" value={form.centerLng} onChange={set('centerLng')} />
      </div>
      <div className="admin-zone__pair">
        <Input id={`${prefix}-zone-radius`} label="Radio (km)" inputMode="decimal" value={form.radiusKm} onChange={set('radiusKm')} />
        <Input id={`${prefix}-zone-country`} label="País" value={form.country} maxLength={2} autoCapitalize="characters"
          onChange={set('country')} />
      </div>
      <Input as="select" id={`${prefix}-zone-active`} label="Estado" value={form.active ? 'ACTIVE' : 'INACTIVE'}
        onChange={(event) => setForm((current) => ({ ...current, active: event.target.value === 'ACTIVE' }))}>
        <option value="ACTIVE">Activa: se puede elegir</option>
        <option value="INACTIVE">Inactiva: no se ofrece</option>
      </Input>
      <FormError message={error} />
      <div className="admin-verification__actions">
        <Button type="submit" variant={onCancel ? 'primary' : 'secondary'} size={onCancel ? 'small' : 'medium'} loading={busy}
          disabled={!complete}>{submitLabel}</Button>
        {onCancel && <Button variant="ghost" size="small" disabled={busy} onClick={onCancel}>Cancelar</Button>}
      </div>
      {children}
    </form>
  )
}

function ZoneRow({ zone, editing, onEdit, onSaved, onCancel, onDelete }) {
  if (editing) {
    return (
      <li className="admin-row">
        <ZoneForm initial={toForm(zone)} submitLabel="Guardar" onCancel={onCancel}
          onSubmit={async (body) => onSaved(await updateZoneRequest(zone.id, body))}>
          {zone.communityCount === 0 && (
            <Button variant="ghost" size="small" className="admin-zone__delete" onClick={() => onDelete(zone)}>Borrar zona</Button>
          )}
        </ZoneForm>
      </li>
    )
  }
  return (
    <li className="admin-row">
      <span className="admin-row__title">{zone.name}</span>
      <span className="admin-row__meta">
        {[zone.country, `${zone.radiusKm} km`, communitiesLabel(zone.communityCount), zone.active ? null : 'Inactiva']
          .filter(Boolean).join(' · ')}
      </span>
      <div className="admin-invite__actions">
        <Button variant="ghost" size="small" onClick={() => onEdit(zone.id)}>Editar</Button>
      </div>
    </li>
  )
}

function ZoneRequests() {
  const { items, hasMore, loading, error, loadMore, reload, remove } = useAdminZoneRequests()
  const [busyId, setBusyId] = useState(null)
  const [rowError, setRowError] = useState({})

  const resolve = async (request) => {
    setBusyId(request.id)
    setRowError((current) => ({ ...current, [request.id]: '' }))
    try {
      await resolveZoneRequest(request.id)
      remove(request.id)
    } catch (err) {
      setRowError((current) => ({ ...current, [request.id]: err.status === 409
        ? 'Ya estaba resuelta. Recarga la lista.'
        : 'No se ha podido resolver. Inténtalo de nuevo.' }))
    } finally {
      setBusyId(null)
    }
  }

  return (
    <section aria-label="Peticiones de zona">
      <h2 className="admin-zone__title">Peticiones</h2>
      {error && (
        <div className="admin-error" role="alert">
          <p>{error}</p>
          <Button variant="ghost" onClick={reload}>Reintentar</Button>
        </div>
      )}
      {loading && items.length === 0 && (
        <ul className="admin-list" aria-label="Cargando peticiones">
          <li className="admin-row admin-row--skeleton">
            <Skeleton width="40%" height="1rem" />
            <Skeleton width="60%" height="0.875rem" />
          </li>
        </ul>
      )}
      {!loading && !error && items.length === 0 && <EmptyNote className="admin-zone__empty" text="No hay peticiones pendientes." />}
      {items.length > 0 && (
        <ul className="admin-list">
          {items.map((request) => (
            <li key={request.id} className="admin-row">
              <span className="admin-row__title">{request.name}</span>
              <span className="admin-row__meta">
                @{request.requesterUsername ?? 'cuenta eliminada'} · {formatDate(request.createdAt)}
              </span>
              {rowError[request.id] && <p className="admin-verification__error" role="alert">{rowError[request.id]}</p>}
              <div className="admin-verification__actions">
                <Button variant="secondary" size="small" loading={busyId === request.id} onClick={() => resolve(request)}>
                  Resuelta
                </Button>
              </div>
            </li>
          ))}
        </ul>
      )}
      {hasMore && (
        <div className="admin-more">
          <LoadMore hasMore loading={loading} onLoadMore={loadMore} />
        </div>
      )}
    </section>
  )
}

/** T82 (D-064.2): the zones communities pick from, and the requests for a missing one. */
export default function AdminZones() {
  const { zones, loading, error, reload, replace, remove } = useAdminZones()
  const [editing, setEditing] = useState(null)
  const [deleting, setDeleting] = useState(null)
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState('')

  const confirmDelete = async () => {
    setDeleteBusy(true)
    setDeleteError('')
    try {
      await deleteZoneRequest(deleting.id)
      remove(deleting.id)
      setDeleting(null)
      setEditing(null)
    } catch (err) {
      setDeleteError(err.status === 409 ? 'Tiene comunidades: desactívala.' : 'No se ha podido borrar. Inténtalo de nuevo.')
    } finally {
      setDeleteBusy(false)
    }
  }

  return (
    <>
      <ZoneRequests />

      <section aria-label="Zonas">
        <h2 className="admin-zone__title">Zonas</h2>
        {error && (
          <div className="admin-error" role="alert">
            <p>{error}</p>
            <Button variant="ghost" onClick={reload}>Reintentar</Button>
          </div>
        )}
        {loading && zones.length === 0 && (
          <ul className="admin-list" aria-label="Cargando zonas">
            <li className="admin-row admin-row--skeleton">
              <Skeleton width="30%" height="1rem" />
              <Skeleton width="50%" height="0.875rem" />
            </li>
          </ul>
        )}
        {zones.length > 0 && (
          <ul className="admin-list">
            {zones.map((zone) => (
              <ZoneRow key={zone.id} zone={zone} editing={editing === zone.id} onEdit={setEditing}
                onCancel={() => setEditing(null)}
                onSaved={(saved) => { replace(saved); setEditing(null) }}
                onDelete={(z) => { setDeleteError(''); setDeleting(z) }} />
            ))}
          </ul>
        )}
      </section>

      <SectionCard title="Añadir zona" className="admin-verification__unverify">
        <ZoneForm initial={EMPTY} submitLabel="Añadir" onSubmit={async (body) => replace(await createZoneRequest(body))} />
      </SectionCard>

      <ConfirmSheet
        open={Boolean(deleting)}
        title="Borrar zona"
        message={deleting ? `«${deleting.name}» dejará de existir.` : ''}
        confirmLabel="Borrar"
        destructive
        loading={deleteBusy}
        error={deleteError}
        onConfirm={confirmDelete}
        onCancel={() => { if (!deleteBusy) setDeleting(null) }}
      />
    </>
  )
}

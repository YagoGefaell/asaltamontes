import { useState } from 'react'
import { getMergePreviewRequest, mergeCommunitiesRequest } from '../../features/admin/services/verification.service.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import FormError from '../../shared/forms/FormError.jsx'
import ConfirmSheet from '../../shared/ui/ConfirmSheet.jsx'
import SectionCard from '../../shared/ui/SectionCard.jsx'

const NAME_MAX = 100

function previewError(err) {
  if (err.status === 404) return 'No existe ninguna comunidad con ese identificador.'
  if (err.status === 400) return 'Elige dos comunidades distintas.'
  if (err.status === 409) return 'La que se fusiona es privada y la que se conserva, pública: su contenido quedaría a la vista.'
  return 'No se ha podido comprobar. Inténtalo de nuevo.'
}

function mergeError(err) {
  if (err.status === 409) return 'Ya existe una comunidad con ese nombre.'
  if (err.status === 404) return 'Alguna de las dos ya no existe.'
  return 'No se ha podido fusionar. Inténtalo de nuevo.'
}

/** The numbers of the preview; the rows that would say 0 of something unusual are left out. */
function MergeNumbers({ preview }) {
  const rows = [
    ['Entran', preview.membersJoining],
    ['Ya estaban en las dos', preview.membersInBoth],
    preview.membersExcluded > 0 && ['Expulsadas que no entran', preview.membersExcluded],
    preview.membersBannedOnlyInFrom > 0 && ['Expulsadas solo de la absorbida, siguen', preview.membersBannedOnlyInFrom],
    ['Quedadas', preview.upcomingEvents > 0 ? `${preview.events} (${preview.upcomingEvents} próximas)` : preview.events],
    ['Publicaciones', preview.posts],
    preview.joinRequests > 0 && ['Solicitudes pendientes', preview.joinRequests],
    ['Miembros después', preview.memberCountAfter],
  ].filter(Boolean)
  return (
    <dl className="admin-fields">
      {rows.map(([label, value]) => (
        <div key={label} className="admin-field">
          <dt>{label}</dt>
          <dd>{value}</dd>
        </div>
      ))}
    </dl>
  )
}

/**
 * T66 (D-052.16): merges a duplicated community into another. Two steps: the numbers of what moves, then the
 * confirmation in a bottom sheet, since it cannot be undone.
 */
export default function AdminMergeCommunities() {
  const [keepSlug, setKeepSlug] = useState('')
  const [fromSlug, setFromSlug] = useState('')
  const [name, setName] = useState('')
  const [preview, setPreview] = useState(null)
  const [checking, setChecking] = useState(false)
  const [error, setError] = useState('')
  const [merging, setMerging] = useState(false)
  const [sheetError, setSheetError] = useState('')
  const [done, setDone] = useState('')

  const edit = (setter) => (event) => {
    setter(event.target.value)
    setDone('')
  }

  const check = async () => {
    setChecking(true)
    setError('')
    setSheetError('')
    try {
      setPreview(await getMergePreviewRequest(keepSlug.trim(), fromSlug.trim()))
    } catch (err) {
      setError(previewError(err))
    } finally {
      setChecking(false)
    }
  }

  const finalName = name.trim() || preview?.keep.name
  const renamed = preview && finalName !== preview.keep.name ? `, que se llamará «${finalName}»` : ''
  const message = preview ? `«${preview.from.name}» pasa a «${preview.keep.name}»${renamed}. No se puede deshacer.` : ''

  const confirm = async () => {
    setMerging(true)
    setSheetError('')
    try {
      await mergeCommunitiesRequest(preview.keep.slug, preview.from.slug, name.trim())
      setDone(`Fusionadas en «${finalName}».`)
      setPreview(null)
      setKeepSlug('')
      setFromSlug('')
      setName('')
    } catch (err) {
      setSheetError(mergeError(err))
    } finally {
      setMerging(false)
    }
  }

  return (
    <SectionCard title="Fusionar comunidades" className="admin-verification__unverify">
      <p className="admin-row__meta">Todo pasa a la que se conserva.</p>
      <Input id="merge-keep" label="Se conserva (identificador)" value={keepSlug} autoCapitalize="none" autoCorrect="off"
        onChange={edit(setKeepSlug)} />
      <Input id="merge-from" label="Se fusiona en ella (identificador)" value={fromSlug} autoCapitalize="none" autoCorrect="off"
        onChange={edit(setFromSlug)} />
      <Input id="merge-name" label="Nombre nuevo (opcional)" value={name} maxLength={NAME_MAX} onChange={edit(setName)} />
      {done && <p className="admin-row__meta">{done}</p>}
      <FormError message={error} />
      <Button variant="secondary" loading={checking} disabled={!keepSlug.trim() || !fromSlug.trim()} onClick={check}>
        Ver qué se mueve
      </Button>
      <ConfirmSheet
        open={Boolean(preview)}
        title="Fusionar comunidades"
        message={message}
        confirmLabel="Fusionar"
        destructive
        loading={merging}
        error={sheetError}
        onConfirm={confirm}
        onCancel={() => { if (!merging) setPreview(null) }}
      >
        {preview && <MergeNumbers preview={preview} />}
      </ConfirmSheet>
    </SectionCard>
  )
}

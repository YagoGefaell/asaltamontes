import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useOwnerRuleWarnings } from '../../features/admin/hooks/useOwnerRuleWarnings.js'
import Button from '../../shared/forms/Button.jsx'
import Input from '../../shared/forms/Input.jsx'
import LoadMore from '../../shared/ui/LoadMore'
import SectionCard from '../../shared/ui/SectionCard.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'

const captainsPath = (slug) => `/admin/communities/${encodeURIComponent(slug)}/captains`

/**
 * T76 (D-061.3): the verified communities whose owner is neither the association's account nor a designated
 * coordinator, each one opening its «Capitanas»; and a field to open the captains of any community.
 */
export default function AdminOwnerRuleWarnings() {
  const navigate = useNavigate()
  const { items, hasMore, loading, error, loadMore, reload } = useOwnerRuleWarnings()
  const [slug, setSlug] = useState('')

  return (
    <SectionCard title="Capitanas" className="admin-verification__unverify">
      {error && (
        <div className="admin-error" role="alert">
          <p>{error}</p>
          <Button variant="ghost" onClick={reload}>Reintentar</Button>
        </div>
      )}
      {loading && items.length === 0 && !error && <Skeleton width="70%" height="1rem" />}
      {!loading && !error && items.length === 0 && (
        <p className="admin-row__meta">Todas las verificadas tienen una propietaria designada o la cuenta de la asociación.</p>
      )}
      {items.length > 0 && (
        <>
          <p className="admin-row__meta">Verificadas cuya propietaria no está designada:</p>
          <ul className="admin-list">
            {items.map((item) => (
              <li key={item.id}>
                <Link to={captainsPath(item.slug)} className="admin-row">
                  <span className="admin-row__title">{item.name}</span>
                  <span className="admin-row__meta">{item.ownerUsername ? `@${item.ownerUsername}` : 'Sin propietaria'}</span>
                </Link>
              </li>
            ))}
          </ul>
        </>
      )}
      {hasMore && <LoadMore hasMore loading={loading} onLoadMore={loadMore} />}
      <form className="admin-captains__form" onSubmit={(event) => { event.preventDefault(); navigate(captainsPath(slug.trim())) }}>
        <Input id="captains-slug" label="Otra comunidad (identificador)" value={slug} autoCapitalize="none" autoCorrect="off"
          onChange={(event) => setSlug(event.target.value)} />
        <Button type="submit" variant="secondary" disabled={!slug.trim()}>Ver capitanas</Button>
      </form>
    </SectionCard>
  )
}

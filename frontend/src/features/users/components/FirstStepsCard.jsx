import { Link } from 'react-router-dom'
import { FiCheck, FiChevronRight, FiX } from 'react-icons/fi'
import { canLocate, useLocateZone } from '../../events/hooks/useLocateZone.js'
import { communityPath } from '../../communities/utils/communityPath.js'
import './FirstStepsCard.css'

function Mark({ done }) {
  return (
    <span className={`first-steps__mark${done ? ' first-steps__mark--done' : ''}`}
      {...(done ? { role: 'img', 'aria-label': 'Hecho' } : { 'aria-hidden': true })}>
      {done && <FiCheck aria-hidden="true" />}
    </span>
  )
}

/** A step: done, a line with a tick and no action; to do, the whole row leads to it. */
function Step({ done, label, to, children }) {
  if (done) {
    return (
      <li className="first-steps__step first-steps__step--done">
        <Mark done />
        <span className="first-steps__label">{label}</span>
      </li>
    )
  }
  return (
    <li className="first-steps__step">
      {to ? (
        <Link to={to} className="first-steps__row">
          <Mark />
          <span className="first-steps__label">{label}</span>
          <FiChevronRight className="first-steps__chevron" aria-hidden="true" />
        </Link>
      ) : (
        <div className="first-steps__row">
          <Mark />
          <span className="first-steps__label">{label}</span>
          {children}
        </div>
      )}
    </li>
  )
}

/**
 * «Primeros pasos» on Home (T86a, D-069): the only block Home shows to a new user that is not content (matiza D-053.2).
 * Three steps that tick themselves from what she does, and a cross to close it for good. Short lines, no explanations:
 * what each step is for is learnt by doing it. `community` and `event` are where each step leads (her zone's
 * community, the next event near her); without them, the lists.
 */
export default function FirstStepsCard({ steps, community, event, onZoneSaved, onClose }) {
  const { locate, locating, error } = useLocateZone(onZoneSaved)

  return (
    <section className="first-steps" aria-labelledby="first-steps-title">
      <div className="first-steps__header">
        <h2 id="first-steps-title" className="first-steps__title">Primeros pasos</h2>
        <button type="button" className="first-steps__close" onClick={onClose} aria-label="Cerrar primeros pasos">
          <FiX aria-hidden="true" />
        </button>
      </div>
      <ol className="first-steps__list">
        <Step done={steps.zone} label="Pon tu zona" to={canLocate() ? null : '/settings/profile'}>
          <button type="button" className="first-steps__action" onClick={locate} disabled={locating}>
            {locating ? 'Buscando…' : 'Usar mi ubicación'}
          </button>
        </Step>
        {/* Done, the community she joined may not be the suggested one: the generic line */}
        <Step done={steps.community}
          label={community && !steps.community ? `Únete a ${community.name}` : 'Únete a una comunidad'}
          to={community ? communityPath(community) : '/communities'} />
        <Step done={steps.event} label="Apúntate a una quedada" to={event ? `/events/${event.id}` : '/events'} />
      </ol>
      {error && <p className="first-steps__error" role="alert">{error}</p>}
    </section>
  )
}

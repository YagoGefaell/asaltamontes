import { Link } from 'react-router-dom'
import { FiCheck, FiChevronRight, FiX } from 'react-icons/fi'
import { canLocate, useLocateZone } from '../../events/hooks/useLocateZone.js'
import { communityPath } from '../../communities/utils/communityPath.js'
import { STEPS } from '../hooks/useFirstSteps.js'
import './FirstStepsCard.css'
import { useTranslation } from 'react-i18next'

function Mark({ done }) {
  const { t } = useTranslation()
  return (
    <span className={`first-steps__mark${done ? ' first-steps__mark--done' : ''}`}
      {...(done ? { role: 'img', 'aria-label': t('firstSteps.done') } : { 'aria-hidden': true })}>
      {done && <FiCheck aria-hidden="true" />}
    </span>
  )
}

/** A step: done, a line with a tick and no action; to do, the whole row leads to it. */
function Step({ done, gone, label, to, children }) {
  if (done && gone) return null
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
 * «Primeros pasos» (T86a, T101, D-069), on her own profile. Five steps that tick themselves from what she does, a plain
 * «n de 5» (no bar, no percentage) and a cross to close it for good. Short lines, no explanations: what each step is
 * for is learnt by doing it. The profile steps open Editar perfil on that field. A step in `steps.gone` (done and
 * already seen done) is not shown; the count still includes it. `community` and `event` are where each step leads (her zone's
 * community, the next event near her); without them, the lists.
 */
export default function FirstStepsCard({ steps, community, event, onZoneSaved, onClose }) {
  const { t } = useTranslation()
  const { locate, locating, error } = useLocateZone(onZoneSaved)
  const done = STEPS.filter((step) => steps[step]).length
  const gone = (step) => Boolean(steps.gone?.includes(step))

  return (
    <section className="first-steps" aria-labelledby="first-steps-title">
      <div className="first-steps__header">
        <h2 id="first-steps-title" className="first-steps__title">{t('firstSteps.title')}</h2>
        <span className="first-steps__count" role="img" aria-label={t('firstSteps.countLabel', { done, total: STEPS.length })}>
          {t('firstSteps.count', { done, total: STEPS.length })}
        </span>
        <button type="button" className="first-steps__close" onClick={onClose} aria-label={t('firstSteps.close')}>
          <FiX aria-hidden="true" />
        </button>
      </div>
      <ol className="first-steps__list">
        <Step done={steps.photo} gone={gone('photo')} label={t('firstSteps.photo')} to="/settings/profile?campo=foto" />
        <Step done={steps.bio} gone={gone('bio')} label={t('firstSteps.bio')} to="/settings/profile?campo=bio" />
        <Step done={steps.zone} gone={gone('zone')} label={t('firstSteps.zone')} to={canLocate() ? null : '/settings/profile'}>
          <button type="button" className="first-steps__action" onClick={locate} disabled={locating}>
            {locating ? t('eventForm.locating') : t('eventForm.useLocation')}
          </button>
        </Step>
        {/* Done, the community she joined may not be the suggested one: the generic line */}
        <Step done={steps.community} gone={gone('community')}
          label={community && !steps.community ? t('firstSteps.joinCommunity', { community: community.name }) : t('firstSteps.joinAny')}
          to={community ? communityPath(community) : '/communities'} />
        <Step done={steps.event} gone={gone('event')} label={t('firstSteps.event')} to={event ? `/events/${event.id}` : '/events'} />
      </ol>
      {error && <p className="first-steps__error" role="alert">{error}</p>}
    </section>
  )
}

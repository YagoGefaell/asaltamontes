import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import Avatar from '../../../shared/ui/Avatar'
import './FollowRequestsRow.css'

/**
 * T40b: fixed first row of Notificaciones while somebody waits for an answer. `total` and `latest` come from the list of
 * pending requests (not the notifications), so it cannot show a request already resolved. Nothing when there are none.
 */
export default function FollowRequestsRow({ total, latest }) {
  const { t } = useTranslation()
  if (!total || !latest) return null
  const who = latest.username
  const detail = total > 1 ? t('followRequests.rowMore', { who, count: total - 1 }) : who

  return (
    <Link to="/notifications/requests" className="frr" aria-label={t('followRequests.rowLabel', { total, detail })}>
      <Avatar src={latest.profilePictureUrl} name={latest.fullName || who} size="md" />
      <span className="frr__text">
        <span className="frr__title">{t('followRequests.rowTitle')}</span>
        <span className="frr__detail">{detail}</span>
      </span>
      <span className="frr__count" aria-hidden="true">{total > 99 ? '99+' : total}</span>
      <span className="frr__arrow" aria-hidden="true">›</span>
    </Link>
  )
}

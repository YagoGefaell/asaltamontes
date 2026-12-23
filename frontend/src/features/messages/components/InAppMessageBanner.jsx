import { useEffect, useRef, useSyncExternalStore } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import Avatar from '../../../shared/ui/Avatar'
import { dismissMessageBanner, getMessageBanner, subscribeMessageBanner } from '../utils/messageBanner'
import './InAppMessageBanner.css'

export const BANNER_MS = 4000
const SWIPE_UP_PX = 30

/**
 * T55b (D-048): a message of another chat while the app is open, at the top as WhatsApp does. A tap opens the chat;
 * it goes by itself after 4 s or when swiped up. Not on the chat list, which already shows it.
 */
export default function InAppMessageBanner() {
  const { t } = useTranslation()
  const banner = useSyncExternalStore(subscribeMessageBanner, getMessageBanner, () => null)
  const navigate = useNavigate()
  const location = useLocation()
  const touchY = useRef(null)
  const onChatList = location.pathname === '/messages' && !new URLSearchParams(location.search).get('conversation')

  useEffect(() => {
    if (!banner) return undefined
    const timer = setTimeout(dismissMessageBanner, BANNER_MS)
    return () => clearTimeout(timer)
  }, [banner])

  if (!banner || onChatList) return null

  const open = () => {
    dismissMessageBanner()
    navigate(`/messages?conversation=${encodeURIComponent(banner.conversationId)}`)
  }

  return (
    <div className="message-banner" role="status" aria-live="polite">
      <button
        type="button"
        className="message-banner__button"
        onClick={open}
        onTouchStart={(e) => { touchY.current = e.touches[0].clientY }}
        onTouchEnd={(e) => {
          if (touchY.current != null && e.changedTouches[0].clientY - touchY.current < -SWIPE_UP_PX) dismissMessageBanner()
          touchY.current = null
        }}
        aria-label={t('messages.bannerLabel', { title: banner.title, text: banner.text })}
      >
        <Avatar src={banner.avatarUrl} name={banner.name || banner.title} size="sm" />
        <span className="message-banner__text">
          <strong>{banner.title}</strong>
          <span>{banner.text}</span>
        </span>
      </button>
    </div>
  )
}

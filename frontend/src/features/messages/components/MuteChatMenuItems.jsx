import { PopoverMenuItem } from '../../../shared/ui/PopoverMenu'
import { isMuted, MUTE_OPTIONS } from '../utils/chatMute'

/** The entries of a menu to mute a chat (8 h, 1 semana, siempre) or to unmute it (T55c, D-049). */
export default function MuteChatMenuItems({ chat, onMute, onUnmute }) {
  if (isMuted(chat)) {
    return <PopoverMenuItem onClick={() => onUnmute(chat.id)}>Dejar de silenciar</PopoverMenuItem>
  }
  return MUTE_OPTIONS.map(({ duration, label }) => (
    <PopoverMenuItem key={duration} onClick={() => onMute(chat.id, duration)}>
      Silenciar {label === 'Siempre' ? 'siempre' : label}
    </PopoverMenuItem>
  ))
}

import i18n from '../../../i18n/index.js'

// Who is offered "Eliminar" on a message. The author deletes her own in any chat (D-030, T29ad). Anyone else needs
// the community moderation, mirroring the hierarchy the server enforces (T20c, T20e): the owner deletes anything, a
// moderator deletes those of plain members, never the owner's or other moderators'. The 403 of the server stays as
// the real defense.
export function canDeleteMessage(message, { moderationRole, currentUsername }) {
  if (!message || message.type === 'SYSTEM' || message.deleted) return false
  if (message.senderUsername && message.senderUsername === currentUsername) return true
  if (!moderationRole) return false
  if (moderationRole === 'OWNER') return true
  return !message.authorRole
}

// Text left in place of a deleted message while the chat is open: by its author or by moderation (T29ad)
export function deletedMessageText(message) {
  return i18n.t(message?.deletedReason === 'MODERATION' ? 'chat.deletedByModeration' : 'chat.deleted')
}

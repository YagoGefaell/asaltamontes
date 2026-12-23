import { useCallback, useContext, useState } from 'react'
import { ConversationsContext } from './conversations.context'
import i18n from '../../../i18n/index.js'
import { muteChatRequest, unmuteChatRequest } from '../services/messages.service'

/** T55c: mute or unmute a chat for her; the list and the counters follow at once. */
export function useChatMute() {
  const { setChatMute } = useContext(ConversationsContext) ?? {}
  const [error, setError] = useState('')

  const mute = useCallback(async (chatId) => {
    setError('')
    try {
      const state = await muteChatRequest(chatId)
      setChatMute?.(chatId, state)
      return state
    } catch (failure) {
      setError(failure.message || i18n.t('messages.muteError'))
      return null
    }
  }, [setChatMute])

  const unmute = useCallback(async (chatId) => {
    setError('')
    try {
      await unmuteChatRequest(chatId)
      const state = { muted: false, forever: false, mutedUntil: null }
      setChatMute?.(chatId, state)
      return state
    } catch (failure) {
      setError(failure.message || i18n.t('messages.unmuteError'))
      return null
    }
  }, [setChatMute])

  return { mute, unmute, error, clearError: () => setError('') }
}

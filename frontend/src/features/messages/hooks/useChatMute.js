import { useCallback, useContext, useState } from 'react'
import { ConversationsContext } from './conversations.context'
import { muteChatRequest, unmuteChatRequest } from '../services/messages.service'

/** T55c: mute or unmute a chat for her; the list and the counters follow at once. */
export function useChatMute() {
  const { setChatMute } = useContext(ConversationsContext) ?? {}
  const [error, setError] = useState('')

  const mute = useCallback(async (chatId, duration) => {
    setError('')
    try {
      const state = await muteChatRequest(chatId, duration)
      setChatMute?.(chatId, state)
      return state
    } catch (failure) {
      setError(failure.message || 'No se ha podido silenciar el chat')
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
      setError(failure.message || 'No se ha podido quitar el silencio')
      return null
    }
  }, [setChatMute])

  return { mute, unmute, error, clearError: () => setError('') }
}

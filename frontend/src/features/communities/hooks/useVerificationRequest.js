import { useCallback, useEffect, useRef, useState } from 'react'
import { getVerificationRequestRequest } from '../services/verification.service.js'
import i18n from '../../../i18n/index.js'

const loadError = () => i18n.t('moderation.verification.loadError')

/** Whether a rejected request still blocks a new one (cooldown, T33 rule 3). */
export function cooldownActive(request, now = Date.now()) {
  return request?.status === 'REJECTED' && Boolean(request.canRequestAgainAt) && new Date(request.canRequestAgainAt).getTime() > now
}

/**
 * Short state of the seal for the owner: 'verified' | 'pending' | 'rejected' | 'none'.
 * A cancelled request (rename, new owner) is just «sin solicitar».
 */
export function verificationState(verified, request) {
  if (verified) return 'verified'
  if (request?.status === 'PENDING') return 'pending'
  if (request?.status === 'REJECTED') return 'rejected'
  return 'none'
}

/** Her last request for the seal of a community (null = never asked). Only the owner asks for it. */
export function useVerificationRequest(slug, enabled = true) {
  const [request, setRequest] = useState(null)
  const [loading, setLoading] = useState(enabled)
  const [error, setError] = useState('')
  const generation = useRef(0)

  const load = useCallback(async () => {
    if (!enabled || !slug) return
    const mine = ++generation.current
    setLoading(true)
    setError('')
    try {
      const last = await getVerificationRequestRequest(slug)
      if (mine === generation.current) setRequest(last)
    } catch {
      if (mine === generation.current) setError(loadError())
    } finally {
      if (mine === generation.current) setLoading(false)
    }
  }, [slug, enabled])

  useEffect(() => {
    load()
  }, [load])

  return { request, setRequest, loading, error, reload: load }
}

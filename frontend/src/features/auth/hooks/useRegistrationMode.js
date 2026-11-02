import { useEffect, useState } from 'react'
import { getRegistrationModeRequest } from '../services/auth.service.js'

/** 'INVITE_ONLY' | 'OPEN', or null while it is being read (T25b). */
export function useRegistrationMode() {
  const [mode, setMode] = useState(null)

  useEffect(() => {
    let active = true
    getRegistrationModeRequest().then((value) => active && setMode(value))
    return () => {
      active = false
    }
  }, [])

  return mode
}

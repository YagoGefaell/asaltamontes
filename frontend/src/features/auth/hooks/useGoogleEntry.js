import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from './useAuth.js'
import { keepReturnTo } from '../returnTo.js'

/**
 * What every "Continuar con Google" button does with the OAuth code (BUG-112). An existing account just gets in
 * (the route guards take her home). A new email creates nothing: she goes to /register, which shows the normal
 * registration form pre-filled with what Google knows, where she adds the invitation and accepts the terms.
 *
 * The pending sign-up travels in the router state only (memory/history entry): nothing in the URL, nothing in
 * localStorage. `inviteCode` is what she had already typed in the registration form, if anything. The event she
 * came from (T60b) travels with it, so she lands on it once the account exists.
 */
export function useGoogleEntry() {
  const { loginWithGoogle } = useAuth()
  const navigate = useNavigate()
  const routerState = useLocation().state

  return async (code, { inviteCode } = {}) => {
    const pending = await loginWithGoogle(code)
    if (pending) {
      navigate('/register', { state: { googleSignup: pending, inviteCode: inviteCode || '', ...keepReturnTo(routerState) } })
    }
  }
}

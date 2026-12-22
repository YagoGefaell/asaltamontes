import { apiClient, authApiClient } from '../../../lib/api-client.js'
import { setAccessToken, clearAccessToken, getAccessToken } from './auth-token.js'
import { storage } from '../../../utils/helpers.js'

function extractAccessToken(payload) {
  if (!payload) return null
  if (typeof payload === 'string') return payload

  const token = payload.accessToken ||
    payload.access_token ||
    payload.token ||
    payload.authorization ||
    payload.authToken ||
    payload?.data?.accessToken ||
    payload?.data?.token

  if (!token || typeof token !== 'string') return null
  return token.startsWith('Bearer ') ? token.slice('Bearer '.length) : token
}

export async function loginRequest({ username, password }) {
  try {
    const response = await authApiClient.post('/auth/login', { username, password })
    const accessToken = extractAccessToken(response)
    if (accessToken) {
      setAccessToken(accessToken)
    }
    return response
  } catch (error) {
    throw new Error(error.message || "La usuaria o la contraseña no son correctas")
  }
}

// Invitation errors (T25) keep their machine-readable code: INVITE_INVALID (400).
export const isInviteError = (error) => error?.code === 'INVITE_INVALID'

// Sign-up without accepting the terms in force (T25c): 400 TERMS_REQUIRED
export const isTermsError = (error) => error?.code === 'TERMS_REQUIRED'

// The token of a pending Google sign-up is missing, expired or invalid (BUG-112): 400 GOOGLE_SIGNUP_INVALID
export const isGoogleSignupExpired = (error) => error?.code === 'GOOGLE_SIGNUP_INVALID'

// Resolves with `null` when an existing account logged in (the access token is stored), or with the pending
// sign-up { signupRequired, signupToken, email, fullName, suggestedUsername } when the email has no account yet:
// nothing is created until completeGoogleSignupRequest (BUG-112).
export async function loginWithGoogleRequest(code) {
  try {
    const response = await authApiClient.post('/auth/google', { code }, {
      headers: {
        'Content-Type': 'application/json'
      }
    })

    if (response?.signupRequired) {
      return response
    }
    const accessToken = extractAccessToken(response)
    if (accessToken) {
      setAccessToken(accessToken)
    }
    return null
  } catch (error) {
    throw new Error("Error al redirigir a Google " + (error.message || "Inténtalo de nuevo"));
  }
}

// Last step of the first Google sign-up: same rules as registering. 400 INVITE_INVALID / TERMS_REQUIRED /
// GOOGLE_SIGNUP_INVALID (expired token), 400 with error.errors (invalid fields), 409 (username taken: error.errors.username;
// or the email already has an account).
export async function completeGoogleSignupRequest({ signupToken, fullName, username, inviteCode, acceptedTermsVersion }) {
  try {
    const body = { signupToken, fullName, username }
    if (inviteCode) body.inviteCode = inviteCode
    if (acceptedTermsVersion) body.acceptedTermsVersion = acceptedTermsVersion
    const response = await authApiClient.post('/auth/google/complete', body)
    const accessToken = extractAccessToken(response)
    if (accessToken) {
      setAccessToken(accessToken)
    }
    return response
  } catch (error) {
    if (error.errors || error.status === 409 || isInviteError(error) || isTermsError(error) || isGoogleSignupExpired(error)) {
      throw error
    }
    throw new Error("Error al crear la cuenta")
  }
}

// 'INVITE_ONLY' | 'OPEN' (T25a). If it cannot be read, assume INVITE_ONLY: showing the field is harmless.
export async function getRegistrationModeRequest() {
  try {
    const response = await authApiClient.get('/auth/registration-mode')
    return response?.mode === 'OPEN' ? 'OPEN' : 'INVITE_ONLY'
  } catch {
    return 'INVITE_ONLY'
  }
}

export async function registerRequest({ fullName, username, email, password, confirmPassword, inviteCode, acceptedTermsVersion }) {
  try {
    const body = { fullName, username, email, password, confirmPassword }
    if (inviteCode) body.inviteCode = inviteCode
    if (acceptedTermsVersion) body.acceptedTermsVersion = acceptedTermsVersion
    const response = await authApiClient.post('/auth/register', body)
    const accessToken = extractAccessToken(response)
    if (accessToken) {
      setAccessToken(accessToken)
    }
    return response;
  } catch (error) {
    if (error.errors || isInviteError(error) || isTermsError(error)) {
      throw error;
    }
    throw new Error("Error al registrarse");
  }
}

// ---------------- EMAIL VERIFICATION (T24a2) ----------------
// Public: the token of the emailed link is the proof. 400 = invalid, used, replaced or expired.
export async function verifyEmailRequest(token) {
  await authApiClient.post('/auth/verify-email', { token })
}

// Sends the link again. 409 = already verified; 429 = too soon (error.retryAfter, in seconds).
export async function resendVerificationEmailRequest() {
  await apiClient.post('/api/users/me/verification-email')
}

// ---------------- PASSWORD RESET AND EMAIL CHANGE (T24b2) ----------------
// Always 202, whether or not the address has an account. 429 carries error.retryAfter.
export async function forgotPasswordRequest(email) {
  await authApiClient.post('/auth/forgot-password', { email })
}

// 400 = invalid link (or password), 409 = the two passwords differ, 429 = too many attempts.
export async function resetPasswordRequest({ token, password, confirmPassword }) {
  await authApiClient.post('/auth/reset-password', { token, password, confirmPassword })
}

// Needs the current password. 403 = wrong password, 409 = in use / same / Google account, 429 = too many.
export async function requestEmailChangeRequest({ newEmail, currentPassword }) {
  await apiClient.post('/api/users/me/email-change', { newEmail, currentPassword })
}

// Public: the token of the link sent to the new address. 400 = invalid or expired.
export async function confirmEmailChangeRequest(token) {
  await authApiClient.post('/auth/confirm-email-change', { token })
}

// ---------------- DELETE ACCOUNT (T24c2) ----------------
// Confirm with { password } or, for Google-only accounts, { googleCode } (code of the re-authentication that
// startGoogleReauthRequest began: fresh login, one-use nonce) (T24e).
// 202 { scheduledFor }; 403 = could not confirm it is her, 409 = only administrator, 429 = error.retryAfter.
export async function deleteAccountRequest({ password, googleCode }) {
  return apiClient.post('/api/users/me/deletion', password ? { password } : { googleCode })
}

// First step for Google-only accounts (T24e): { url, state }. The caller keeps the state and sends her to the URL;
// 409 when she has a password or the Google confirmation is not configured.
export async function startGoogleReauthRequest() {
  return apiClient.post('/api/users/me/deletion/google-reauth')
}

// ---------------- CREATE PASSWORD (T24g) ----------------
// Google-only accounts: first { url, state } of the Google re-authentication (T24e flow); 409 if she has a password.
export async function startPasswordGoogleReauthRequest() {
  return apiClient.post('/api/users/me/password/google-reauth')
}

// 204; 403 = could not confirm it is her (start again), 409 = mismatch or she already has one, 429 = error.retryAfter.
export async function createPasswordRequest({ password, confirmPassword, googleCode }) {
  await apiClient.post('/api/users/me/password', { password, confirmPassword, googleCode })
}

// ---------------- LOGOUT EVERYWHERE ----------------
// Revokes every session of the user (all devices). The caller then runs the normal logout.
export async function logoutEverywhereRequest() {
  try {
    await apiClient.post('/api/users/me/sessions/revoke-all')
  } catch {
    throw new Error("No se han podido cerrar las sesiones")
  }
}

// ---------------- LOGOUT ----------------
export async function logoutRequest() {
  try {
    await authApiClient.post('/auth/logout')
    return;
  } catch {
    throw new Error("Error al cerrar sesión")
  } finally {
    clearAccessToken()
    // Clear any localStorage data that might contain sensitive info
    storage.clearAppData()
  }
}

// ---------------- VERIFY SESSION ----------------
export async function verifySessionRequest() {
  // If no access token in memory, try refresh first to avoid 403 logs
  if (!getAccessToken()) {
    const refreshed = await refreshTokenRequest()
    if (!refreshed) return false
  }

  try {
    await apiClient.get('/api/users/me')
    return true
  } catch (error) {
    if (error.status !== 401 && error.status !== 403) {
      return false
    }

    // Token might be expired, try refresh once more
    const refreshed = await refreshTokenRequest()
    if (!refreshed) return false

    try {
      await apiClient.get('/api/users/me')
      return true
    } catch {
      return false
    }
  }
}

// ---------------- REFRESH TOKEN ----------------
// Returns false when the server rejected the refresh (401/403: the session is over). With
// rethrowTransient, network/timeout/5xx errors are thrown (marked `transient`) instead of reported as
// a rejected session, so the caller does not log the user out because of a deploy or a flaky network.
export async function refreshTokenRequest({ rethrowTransient = false } = {}) {
  try {
    const response = await authApiClient.post('/auth/refresh')
    const accessToken = extractAccessToken(response)
    if (accessToken) {
      setAccessToken(accessToken)
    }
    return true
  } catch (error) {
    if (rethrowTransient && error.status !== 401 && error.status !== 403) {
      error.transient = true
      throw error
    }
    return false
  }
}

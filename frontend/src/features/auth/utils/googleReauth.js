// The state of a Google re-authentication (T24e) lives in this tab only: sessionStorage, short-lived, used once.
// Google always comes back to the same registered address (/settings/delete-account/google-return), so the purpose
// travels with the state: what she started is what runs on the way back (T24g).
const KEY = "google-reauth-state";
const MAX_AGE_MS = 10 * 60 * 1000;

export const REAUTH_DELETE_ACCOUNT = "delete-account";
export const REAUTH_CREATE_PASSWORD = "create-password";
const PURPOSES = [REAUTH_DELETE_ACCOUNT, REAUTH_CREATE_PASSWORD];

export function rememberReauthState(state, purpose = REAUTH_DELETE_ACCOUNT) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ state, purpose, at: Date.now() }));
  } catch {
    // Private mode: without storage the return cannot be checked and the confirmation fails closed
  }
}

/**
 * Once: the purpose this tab started, if `state` is its own and it is recent; `null` otherwise. The stored value is
 * always dropped. A value saved before T24g has no purpose: it was a deletion.
 */
export function consumeReauthPurpose(state) {
  try {
    const raw = sessionStorage.getItem(KEY);
    sessionStorage.removeItem(KEY);
    if (!raw || !state) return null;
    const saved = JSON.parse(raw);
    if (saved.state !== state || !(Date.now() - saved.at <= MAX_AGE_MS)) return null;
    const purpose = saved.purpose ?? REAUTH_DELETE_ACCOUNT;
    return PURPOSES.includes(purpose) ? purpose : null;
  } catch {
    return null;
  }
}

/** True once if `state` is the one this tab started and it is recent (any purpose). */
export function consumeReauthState(state) {
  return consumeReauthPurpose(state) !== null;
}

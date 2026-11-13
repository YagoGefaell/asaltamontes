// The state of a Google re-authentication (T24e) lives in this tab only: sessionStorage, short-lived, used once.
const KEY = "google-reauth-state";
const MAX_AGE_MS = 10 * 60 * 1000;

export function rememberReauthState(state) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ state, at: Date.now() }));
  } catch {
    // Private mode: without storage the return cannot be checked and the confirmation fails closed
  }
}

/** True once if `state` is the one this tab started and it is recent. The stored value is always dropped. */
export function consumeReauthState(state) {
  try {
    const raw = sessionStorage.getItem(KEY);
    sessionStorage.removeItem(KEY);
    if (!raw || !state) return false;
    const saved = JSON.parse(raw);
    return saved.state === state && Date.now() - saved.at <= MAX_AGE_MS;
  } catch {
    return false;
  }
}

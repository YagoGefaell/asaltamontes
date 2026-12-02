/**
 * Whether there is a screen of the app before this one to go back to (T71). React Router's BrowserRouter keeps its
 * position in `history.state.idx`: 0 on the first entry of the app, also after a `replace` (session restored, guards,
 * the index route). The location key cannot tell: only the very first entry is "default", and a replace on it gets a
 * new one, so `navigate(-1)` went nowhere (or out of the app) when it was opened from a notification or a link.
 * Without that index (MemoryRouter in tests) the key is the best there is.
 */
export function canGoBackInApp(location) {
  const idx = typeof window === "undefined" ? undefined : window.history.state?.idx;
  if (typeof idx === "number") return idx > 0;
  return location.key !== "default";
}

/** Back inside the app, or to `fallback` (replacing this entry) when there is no screen of the app before (T71). */
export function goBackInApp(navigate, location, fallback) {
  if (canGoBackInApp(location)) navigate(-1);
  else navigate(fallback, { replace: true });
}

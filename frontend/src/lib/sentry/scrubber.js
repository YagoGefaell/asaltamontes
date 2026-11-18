// T27c (D-043): last filter before an error leaves the browser. Sentry is a third party: only the technical data of
// the error (type, stack, release, environment) may go out. Same policy as the backend (SentryEventScrubber):
// nothing that identifies a person or carries her content. Users have no public_id (D-021 addresses them by
// username), so there is no safe identifier: no user at all.

// Only our own hashed bundles keep their URL. Anything else (a browser extension, an inline script whose file name is
// the page URL, with a username or a slug) is replaced: it can identify her or reveal what she has installed.
const ownFile = (url, origin) =>
  typeof url === 'string' && Boolean(origin) && new RegExp(`^${origin.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}/(assets/[\\w.-]+\\.js|config\\.js)(\\?[^#]*)?(#.*)?$`).test(url)
const clean = (url, origin) => (ownFile(url, origin) ? url.split(/[?#]/)[0] : '<redacted>')

export function scrubEvent(event, _hint, origin = globalThis.location?.origin) {
  if (!event) return event
  // Request: URL, query string, headers and cookies are all dropped (the URL may carry a username, a slug or a signature)
  delete event.request
  delete event.user
  delete event.extra
  delete event.tags
  delete event.breadcrumbs
  delete event.message
  delete event.logentry
  delete event.transaction
  delete event.server_name
  event.contexts = {}

  let frames = 0
  let own = 0
  for (const exception of event.exception?.values ?? []) {
    // Never the text: it can quote a username, an email or a token. Type + stack are enough to triage
    delete exception.value
    if (exception.mechanism) delete exception.mechanism.data
    for (const frame of exception.stacktrace?.frames ?? []) {
      frames++
      if (ownFile(frame.filename, origin) || ownFile(frame.abs_path, origin)) own++
      if (frame.filename) frame.filename = clean(frame.filename, origin)
      if (frame.abs_path) frame.abs_path = clean(frame.abs_path, origin)
      delete frame.vars
    }
  }
  // Errors with a stack but none of it ours (extensions, injected scripts) are not ours to report
  if (frames > 0 && own === 0) return null
  return event
}

// No breadcrumbs at all: clicks carry element text, fetch/XHR carry URLs, navigation carries routes
export const dropBreadcrumb = () => null

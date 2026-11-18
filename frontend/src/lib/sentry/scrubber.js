// T27c (D-043): last filter before an error leaves the browser. Sentry is a third party: only the technical data of
// the error (type, stack, release, environment) may go out. Same policy as the backend (SentryEventScrubber):
// nothing that identifies a person or carries her content. Users have no public_id (D-021 addresses them by
// username), so there is no safe identifier: no user at all.

// Hashed asset URLs only; a query or a hash could carry a signed URL (?e=&s=) or a username
const stripQueryAndHash = (url) => (typeof url === 'string' ? url.split(/[?#]/)[0] : url)

export function scrubEvent(event) {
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

  for (const exception of event.exception?.values ?? []) {
    // Never the text: it can quote a username, an email or a token. Type + stack are enough to triage
    delete exception.value
    if (exception.mechanism) delete exception.mechanism.data
    for (const frame of exception.stacktrace?.frames ?? []) {
      if (frame.filename) frame.filename = stripQueryAndHash(frame.filename)
      if (frame.abs_path) frame.abs_path = stripQueryAndHash(frame.abs_path)
      delete frame.vars
    }
  }
  return event
}

// No breadcrumbs at all: clicks carry element text, fetch/XHR carry URLs, navigation carries routes
export const dropBreadcrumb = () => null

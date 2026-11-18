// T27c (D-043): error reporting to Sentry (EU), off unless the runtime config has a DSN.
// The SDK is loaded with a dynamic import() only then: without a DSN there is no request to Sentry and no chunk download.
import { readRuntimeConfig } from '../../config/runtimeConfig.js'
import { dropBreadcrumb, scrubEvent } from './scrubber.js'

let sdkPromise = null

/**
 * Starts the reporting when there is a DSN. Never throws and never blocks the app: if the SDK cannot be loaded
 * (offline, ad blocker) the app keeps working without reports. Resolves to whether the SDK was initialised.
 */
export function initErrorReporting({
  config = readRuntimeConfig(),
  importSdk = () => import('./sentryClient.js'),
  origin = globalThis.window?.location?.origin,
} = {}) {
  if (!config.sentryDsn || sdkPromise) return Promise.resolve(false)
  sdkPromise = importSdk()
    .then((Sentry) => {
      Sentry.init({
        dsn: config.sentryDsn,
        environment: config.sentryEnvironment || undefined,
        release: config.sentryRelease || undefined,
        sendDefaultPii: false,
        tracesSampleRate: 0,
        maxBreadcrumbs: 0,
        // No default integrations: no breadcrumbs (console, DOM, fetch, history), no request context, no replay.
        // Only unhandled errors and rejections, and de-duplication so a render loop does not burn the free quota.
        defaultIntegrations: false,
        integrations: [Sentry.globalHandlersIntegration(), Sentry.dedupeIntegration()],
        // Browser extensions throw errors that are not ours
        allowUrls: origin ? [origin] : undefined,
        beforeSend: scrubEvent,
        beforeBreadcrumb: dropBreadcrumb,
      })
      return Sentry
    })
    .catch(() => null)
  return sdkPromise.then((sdk) => Boolean(sdk))
}

/** Reports an error caught by the ErrorBoundary. No-op without a DSN or if the SDK did not load. */
export function reportError(error) {
  if (!sdkPromise) return
  sdkPromise.then((sdk) => sdk?.captureException(error)).catch(() => {})
}

// Test helper: forget the state between tests
export function resetErrorReportingForTests() {
  sdkPromise = null
}

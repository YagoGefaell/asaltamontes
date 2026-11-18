// T27c: the only door to the Sentry SDK. errorReporting.js loads it with import() when there is a DSN. Named exports
// (not the whole package) so the bundler drops what is not used: no replay, no feedback, no tracing.
export { init, captureException, globalHandlersIntegration, dedupeIntegration } from '@sentry/browser'

import { afterEach, describe, expect, it, vi } from 'vitest'
import { initErrorReporting, reportError, resetErrorReportingForTests } from './errorReporting.js'
import { dropBreadcrumb, scrubEvent } from './scrubber.js'

const DSN = 'https://abc123@o1.ingest.de.sentry.io/456'

const fakeSdk = () => ({
  init: vi.fn(),
  captureException: vi.fn(),
  globalHandlersIntegration: vi.fn(() => ({ name: 'GlobalHandlers' })),
  dedupeIntegration: vi.fn(() => ({ name: 'Dedupe' })),
})

afterEach(() => resetErrorReportingForTests())

describe('initErrorReporting', () => {
  it('without DSN it neither imports the SDK nor initialises it', async () => {
    const importSdk = vi.fn()
    expect(await initErrorReporting({ config: { sentryDsn: '' }, importSdk })).toBe(false)
    expect(importSdk).not.toHaveBeenCalled()
    reportError(new Error('x')) // no-op, must not throw
  })

  it('with DSN it initialises the SDK once, without personal data, tracing, breadcrumbs or default integrations', async () => {
    const sdk = fakeSdk()
    const importSdk = vi.fn(() => Promise.resolve(sdk))
    const config = { sentryDsn: DSN, sentryEnvironment: 'staging', sentryRelease: 'v1.2.3' }
    expect(await initErrorReporting({ config, importSdk, origin: 'https://app.example' })).toBe(true)
    expect(await initErrorReporting({ config, importSdk })).toBe(false)
    expect(importSdk).toHaveBeenCalledTimes(1)
    expect(sdk.init).toHaveBeenCalledTimes(1)
    const options = sdk.init.mock.calls[0][0]
    expect(options).toMatchObject({
      dsn: DSN,
      environment: 'staging',
      release: 'v1.2.3',
      sendDefaultPii: false,
      tracesSampleRate: 0,
      maxBreadcrumbs: 0,
      defaultIntegrations: false,
      allowUrls: ['https://app.example'],
    })
    expect(options.integrations.map((i) => i.name)).toEqual(['GlobalHandlers', 'Dedupe'])
    expect(options.beforeSend).toBe(scrubEvent)
    expect(options.beforeBreadcrumb).toBe(dropBreadcrumb)
  })

  it('reports ErrorBoundary errors through the SDK', async () => {
    const sdk = fakeSdk()
    await initErrorReporting({ config: { sentryDsn: DSN }, importSdk: () => Promise.resolve(sdk) })
    const error = new Error('boom')
    reportError(error)
    await vi.waitFor(() => expect(sdk.captureException).toHaveBeenCalledWith(error))
  })

  it('never breaks the app when the SDK cannot be loaded', async () => {
    const importSdk = () => Promise.reject(new Error('offline'))
    expect(await initErrorReporting({ config: { sentryDsn: DSN }, importSdk })).toBe(false)
    expect(() => reportError(new Error('x'))).not.toThrow()
  })
})

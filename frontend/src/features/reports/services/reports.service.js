import { apiClient } from '../../../lib/api-client.js'
import i18n from '../../../i18n/index.js'

export const REPORT_DETAILS_MAX = 1000

export const REPORT_REASONS = [
  // The label of each one is report.reasons.<value> (T131)
  { value: 'SPAM' },
  { value: 'HARASSMENT' },
  { value: 'HATE' },
  { value: 'INAPPROPRIATE' },
  { value: 'DANGEROUS' },
  { value: 'FAKE_ACCOUNT' },
  { value: 'OTHER' },
]

/**
 * Reports something (T23b). `targetType`: USER | MESSAGE | POST | COMMENT | EVENT | COMMUNITY.
 * `target`: username (USER), slug (COMMUNITY) or public uuid (the rest). `details` is required for OTHER.
 * Keeps status and retryAfter so the sheet can tell 404, 409 and 429 apart.
 */
export async function createReportRequest({ targetType, target, reason, details }) {
  try {
    return await apiClient.post('/api/reports', { targetType, target, reason, details: details?.trim() || null })
  } catch (error) {
    const wrapped = new Error(error.message || i18n.t('report.errorShort'))
    wrapped.status = error.status
    wrapped.retryAfter = error.retryAfter
    throw wrapped
  }
}

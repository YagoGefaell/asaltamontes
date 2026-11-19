import { apiClient } from '../../lib/api-client.js'

/** `{ enabled, publicKey }`: the server has no VAPID keys when `enabled` is false (T42c). */
export async function getWebPushConfigRequest() {
  const config = await apiClient.get('/api/push/web-config')
  return { enabled: config?.enabled === true, publicKey: config?.publicKey ?? null }
}

/** Idempotent by channel + endpoint: registering again refreshes the device (T42a). */
export function registerPushDeviceRequest({ endpoint, p256dh, auth, label }) {
  return apiClient.post('/api/push/devices', {
    channel: 'WEB_PUSH',
    token: endpoint,
    p256dh,
    auth,
    platform: 'WEB',
    label,
  })
}

/** By endpoint (it is a secret, so POST and not in the URL). Idempotent. */
export function unregisterPushDeviceRequest(endpoint) {
  return apiClient.post('/api/push/devices/unregister', { channel: 'WEB_PUSH', token: endpoint })
}

/** The caller's devices, most recently used first. Never carries tokens (T42a). */
export async function getPushDevicesRequest() {
  const devices = await apiClient.get('/api/push/devices')
  return Array.isArray(devices) ? devices : []
}

export function removePushDeviceRequest(publicId) {
  return apiClient.delete(`/api/push/devices/${encodeURIComponent(publicId)}`)
}

/**
 * T49c: sends a fixed test notice to one of her devices and returns the real outcome:
 * `{ result: DELIVERED|GONE|FAILED, status, reason, message }`, `message` in Spanish. Limited to 3 a minute.
 */
export function testPushDeviceRequest(publicId) {
  return apiClient.post(`/api/push/devices/${encodeURIComponent(publicId)}/test`)
}

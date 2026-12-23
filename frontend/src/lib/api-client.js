import { API_CONFIG } from '../config/constants.js'
import { getAccessToken } from '../features/auth/services/auth-token.js'
import { currentLanguage } from '../i18n/index.js'

class ApiClient {
  constructor(enableAutoRefresh = true, baseURL = API_CONFIG.BASE_URL) {
    this.baseURL = baseURL
    this.timeout = API_CONFIG.TIMEOUT
    this.enableAutoRefresh = enableAutoRefresh
    this.isRefreshing = false
    this.refreshPromise = null
    this.logoutCallback = null
    this.emailNotVerifiedCallback = null
  }

  async request(endpoint, options = {}) {
    return this._makeRequest(endpoint, options, false)
  }

  async _makeRequest(endpoint, options = {}, isRetry = false) {
    const controller = new AbortController()
    const timeoutId = setTimeout(() => controller.abort(), this.timeout)

    const accessToken = getAccessToken()
    const authHeader = accessToken && !this._isTokenlessEndpoint(endpoint)
      ? { Authorization: `Bearer ${accessToken}` }
      : {}

    // `responseType: 'blob'` hands back the raw body (file downloads); it is not a fetch option
    const { responseType, headers: extraHeaders, ...fetchOptions } = options

    // BUG-031: `headers` is built AFTER spreading the rest of the options; spreading `options` last used to replace the
    // merged object and drop Authorization. The caller's headers still win over the defaults (e.g. Accept).
    const config = {
      credentials: 'include',
      mode: 'cors',
      signal: controller.signal,
      ...fetchOptions,
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
        // T131c: the server writes its errors in the language of the interface
        'Accept-Language': currentLanguage(),
        ...authHeader,
        ...extraHeaders,
      },
    }

    try {
      const response = await fetch(`${this.baseURL}${endpoint}`, config)
      clearTimeout(timeoutId)
      
      // Only 401 means the session (access token) is no longer valid; 403 is a real permission error
      if (response.status === 401 && 
          !isRetry && 
          this.enableAutoRefresh && 
          !this._isAuthEndpoint(endpoint)) {
        try {
          const refreshSuccess = await this._handleTokenRefresh()
          if (refreshSuccess) {
            return this._makeRequest(endpoint, options, true)
          } else {
            const error = new Error('Session expired')
            error.status = response.status
            throw error
          }
        } catch (refreshError) {
          if (refreshError.status || refreshError.transient) {
            throw refreshError
          } else {
            const error = new Error('Authentication failed')
            error.status = response.status
            throw error
          }
        }
      }
      
      return await this.handleResponse(response, responseType)
    } catch (error) {
      clearTimeout(timeoutId)
      throw this.handleError(error)
    }
  }

  async _handleTokenRefresh() {
    if (this.isRefreshing && this.refreshPromise) {
      return await this.refreshPromise
    }

    this.isRefreshing = true
    this.refreshPromise = this._performRefresh()
    
    try {
      const result = await this.refreshPromise
      return result
    } finally {
      this.isRefreshing = false
      this.refreshPromise = null
    }
  }

  async _performRefresh() {
    try {
      const { refreshTokenRequest } = await import('../features/auth/services/auth.service.js')
      const success = await refreshTokenRequest({ rethrowTransient: true })
      
      if (success) {
        return true
      } else {
        this._handleLogout()
        return false
      }
    } catch (error) {
      // Network, timeout or 5xx while renewing: the session may still be valid, so do not log out (BUG-055)
      if (error.transient) throw error
      this._handleLogout()
      return false
    }
  }

  _isAuthEndpoint(endpoint) {
    const authEndpoints = ['/auth/login', '/auth/register', '/auth/refresh', '/auth/logout']
    return authEndpoints.some(authPath => endpoint.includes(authPath))
  }

  _isTokenlessEndpoint(endpoint) {
    const tokenlessEndpoints = ['/auth/login', '/auth/register', '/auth/refresh']
    return tokenlessEndpoints.some(authPath => endpoint.includes(authPath))
  }

  /**
   * Renews the access token with the refresh cookie, sharing an ongoing refresh if there is one.
   * Returns false (and logs out) if the server rejected the session; throws (`transient`) if it could not be
   * reached, without logging out. Used by the WebSocket (T11).
   */
  async refreshSession() {
    return this._handleTokenRefresh()
  }

  /** Ends the session on the client (the server rejected it), as when a refresh fails. */
  expireSession() {
    this._handleLogout()
  }

  /** Called when an action is refused with 403 EMAIL_NOT_VERIFIED (T24a2), so the app can send her to verify. */
  setEmailNotVerifiedCallback(callback) {
    this.emailNotVerifiedCallback = callback
  }

  setLogoutCallback(callback) {
    this.logoutCallback = callback
  }

  _handleLogout() {
    if (this.logoutCallback) {
      this.logoutCallback()
    }
  }

  async handleResponse(response, responseType) {
    if (response.ok) {
      if (responseType === 'blob') return await response.blob()

      const contentType = response.headers.get('content-type')
      
      if (contentType && contentType.includes('application/json')) {
        return await response.json()
      }
      
      const text = await response.text()
      return text || null
    }

    let errorMessage = 'An error occurred'
    let errors = null
    let errorCode = null

    try {
      const errorData = await response.json()
      // ProblemDetail uses 'detail', but also support 'message' and 'error' for compatibility
      errorMessage = errorData.detail || errorData.message || errorData.error || errorMessage
      
      errorCode = errorData.code

      // Extract individual field errors if present
      if (errorData.errors) {
        errors = errorData.errors
      }
    } catch {
      // JSON parsing failed, use a generic message based on status
      if (response.status >= 500) {
        errorMessage = 'Error del servidor. Por favor, inténtalo más tarde.'
      } else if (response.status === 401) {
        errorMessage = 'No autorizado'
      } else if (response.status === 403) {
        errorMessage = 'Acceso denegado'
      } else if (response.status === 404) {
        errorMessage = 'Recurso no encontrado'
      } else if (response.status === 409) {
        errorMessage = 'La usuaria ya existe'
      } else {
        errorMessage = response.statusText || errorMessage
      }
    }

    const error = new Error(errorMessage)
    error.status = response.status
    // Machine-readable ProblemDetail code, e.g. EMAIL_NOT_VERIFIED (T24a)
    if (typeof errorCode === 'string') error.code = errorCode
    if (errorCode === 'EMAIL_NOT_VERIFIED') this.emailNotVerifiedCallback?.()

    // 429 carries Retry-After in seconds (T19b); an HTTP date is not used by the backend
    const retryAfter = Number.parseInt(response.headers.get('Retry-After') ?? '', 10)
    if (Number.isFinite(retryAfter) && retryAfter >= 0) {
      error.retryAfter = retryAfter
    }

    // Attach field errors if they exist
    if (errors) {
      error.errors = errors
    }
    
    throw error
  }

  handleError(error) {
    if (error.name === 'AbortError') {
      const timeoutError = new Error('Request timeout')
      timeoutError.code = 'TIMEOUT'
      return timeoutError
    }

    if (!navigator.onLine) {
      const networkError = new Error('No internet connection')
      networkError.code = 'NETWORK_ERROR'
      return networkError
    }

    // fetch rejects with a TypeError when there is no answer at all; its text depends on the browser («Failed to
    // fetch», «Load failed», «NetworkError when…»), so it is recognised by its type and marked (T127)
    if (error instanceof TypeError && error.status === undefined && !error.code) {
      error.code = 'NETWORK_ERROR'
    }

    return error
  }

  // HTTP Methods
  async get(endpoint, options = {}) {
    return this.request(endpoint, { method: 'GET', ...options })
  }

  async post(endpoint, data, options = {}) {
    return this.request(endpoint, {
      method: 'POST',
      body: JSON.stringify(data),
      ...options,
    })
  }

  async put(endpoint, data, options = {}) {
    return this.request(endpoint, {
      method: 'PUT',
      body: JSON.stringify(data),
      ...options,
    })
  }

  async patch(endpoint, data, options = {}) {
    return this.request(endpoint, {
      method: 'PATCH',
      body: JSON.stringify(data),
      ...options,
    })
  }

  async delete(endpoint, options = {}) {
    return this.request(endpoint, { method: 'DELETE', ...options })
  }
}

// Create and export instances
/**
 * The request got no answer (no network, airplane mode, timeout): screens show the connection notice with «Reintentar»
 * instead of the error text (T127). A server answer (403, 404, 5xx…) is not one, so its own message still shows.
 */
export function isConnectionError(error) {
  if (!error || error.status !== undefined) return false
  return error.code === 'NETWORK_ERROR' || error.code === 'TIMEOUT' || error instanceof TypeError
}

/**
 * For the services that rewrap an error with their own fallback text: the new error keeps whether it was the
 * connection (its code), so the screen can still tell (T127). A server answer keeps only its text, as before.
 */
export function serviceError(error, fallback) {
  const wrapped = new Error(error?.message || fallback)
  if (isConnectionError(error)) wrapped.code = error.code ?? 'NETWORK_ERROR'
  return wrapped
}

export const apiClient = new ApiClient()

// Auth client without automatic refresh (to avoid infinite loops)
export const authApiClient = new ApiClient(false)

export default apiClient
export { ApiClient }
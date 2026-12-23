export const formatters = {

  capitalize: (str) => {
    return str
      .toLowerCase()
      .split(' ')
      .map(word => word.charAt(0).toUpperCase() + word.slice(1))
      .join(' ')
  },

  truncate: (str, maxLength = 50) => {
    if (str.length <= maxLength) return str
    return str.slice(0, maxLength).trim() + '...'
  },

  username: (username) => {
    return username.toLowerCase().trim()
  },

  avatar: (profilePictureUrl, fullName, username) => {
    if (profilePictureUrl) return profilePictureUrl;
    
    const name = fullName || username || 'Usuario';
    const initial = name.trim().charAt(0).toUpperCase() || '?';
    return `https://ui-avatars.com/api/?name=${encodeURIComponent(initial)}&background=178B9F&color=fff&size=200&bold=true`;
  },

  getInitial: (fullName, username) => {
    const name = fullName || username || 'Usuario';
    return name.trim().charAt(0).toUpperCase() || '?';
  },
}

// Device choices that are not data of the user: clearAppData (on start and on logout) never removes them.
// Without this, the "asaltamontes" match below wiped the cookie notice decision on every reload (BUG-95).
// (T131: the interface language, the screens without a session use it too)
const DEVICE_KEYS = ['asaltamontes.cookieNoticeSeen', 'asaltamontes.pushCardDismissed', 'asaltamontes.language']
// Data of a user that should survive a reload but not a logout, by key prefix (one key per user, BUG-96)
// (T42d: the id of this browser's push device is hers too: Ajustes marks it in her list)
// (T101: the steps of «Primeros pasos» she has already seen done)
const USER_DATA_PREFIXES = ['asaltamontes.recentSearches.', 'asaltamontes.pushDeviceId', 'asaltamontes.firstStepsSeen.']

export const storage = {
  set: (key, value) => {
    try {
      localStorage.setItem(key, JSON.stringify(value))
      return true
    } catch (error) {
      console.warn('Error saving to localStorage:', error)
      return false
    }
  },

  get: (key, defaultValue = null) => {
    try {
      const item = localStorage.getItem(key)
      return item ? JSON.parse(item) : defaultValue
    } catch (error) {
      console.warn('Error reading from localStorage:', error)
      return defaultValue
    }
  },

  remove: (key) => {
    try {
      localStorage.removeItem(key)
      return true
    } catch (error) {
      console.warn('Error removing from localStorage:', error)
      return false
    }
  },

  clear: () => {
    try {
      localStorage.clear()
      return true
    } catch (error) {
      console.warn('Error clearing localStorage:', error)
      return false
    }
  },

  // On start ({ keepUserData: true }) the user's own data survives the reload; on logout everything but DEVICE_KEYS goes
  clearAppData: ({ keepUserData = false } = {}) => {
    try {
      const appKeys = [
        'user', 'auth', 'token', 'session', 'profile',
        'settings', 'preferences', 'theme', 'language',
        'asaltamontes', 'app-state', 'redux-persist'
      ]

      appKeys.forEach(key => {
        if (localStorage.getItem(key)) {
          localStorage.removeItem(key)
        }
      })

      Object.keys(localStorage).forEach(key => {
        if (DEVICE_KEYS.includes(key)) return
        if (keepUserData && USER_DATA_PREFIXES.some(prefix => key.startsWith(prefix))) return
        if (key.toLowerCase().includes('asaltamontes') || 
            key.toLowerCase().includes('auth') ||
            key.toLowerCase().includes('user')) {
          localStorage.removeItem(key)
        }
      })

      return true
    } catch (error) {
      console.warn('Error clearing app localStorage:', error)
      return false
    }
  },
}

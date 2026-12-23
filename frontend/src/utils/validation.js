/**
 * Validation utility functions
 */
import { VALIDATION } from '../config/constants.js'
import i18n from '../i18n/index.js'

// Read at call time, so the message is in the language active when she submits (T131)
const t = (key, values) => i18n.t(`validation.${key}`, values)

export const validators = {
  /**
   * Validate email format
   */
  email: (email) => {
    if (!email) return t('emailRequired')
    if (!VALIDATION.EMAIL.PATTERN.test(email)) {
      return t('emailInvalid')
    }
    return null
  },

  /**
   * Validate username
   */
  username: (username) => {
    if (!username) return t('usernameRequired')
    if (username.length < VALIDATION.USERNAME.MIN_LENGTH || username.length > VALIDATION.USERNAME.MAX_LENGTH) {
      return t('length', { min: VALIDATION.USERNAME.MIN_LENGTH, max: VALIDATION.USERNAME.MAX_LENGTH })
    }
    if (!VALIDATION.USERNAME.PATTERN.test(username)) {
      return t('usernamePattern')
    }
    return null
  },

  /**
   * Validate password
   */
  password: (password) => {
    if (!password) return t('passwordRequired')
    if (password.length < VALIDATION.PASSWORD.MIN_LENGTH || password.length > VALIDATION.PASSWORD.MAX_LENGTH) {
      return t('length', { min: VALIDATION.PASSWORD.MIN_LENGTH, max: VALIDATION.PASSWORD.MAX_LENGTH })
    }
    return null
  },

  /**
   * Validate password confirmation
   */
  confirmPassword: (password, confirmPassword) => {
    if (!confirmPassword) return t('confirmPasswordRequired')
    if (password !== confirmPassword) {
      return t('passwordMismatch')
    }
    return null
  },

  /**
   * Validate required field
   */
  required: (value) => {
    if (!value || (typeof value === 'string' && !value.trim())) {
      return t('required')
    }
    return null
  },

  /**
   * Validate required field with custom message
   */
  requiredField: (value, fieldName) => {
    if (!value || (typeof value === 'string' && !value.trim())) {
      return t('requiredField', { field: fieldName })
    }
    return null
  },

  /**
   * Validate full name
   */
  fullName: (fullName) => {
    if (!fullName || !fullName.trim()) return t('fullNameRequired')
    const name = fullName.trim()
    if (name.length < VALIDATION.FULL_NAME.MIN_LENGTH || name.length > VALIDATION.FULL_NAME.MAX_LENGTH) {
      return t('length', { min: VALIDATION.FULL_NAME.MIN_LENGTH, max: VALIDATION.FULL_NAME.MAX_LENGTH })
    }
    if (!VALIDATION.FULL_NAME.PATTERN.test(name)) {
      return t('fullNamePattern')
    }
    return null
  },
}

/**
 * Validate multiple fields at once
 */
export const validateForm = (data, rules) => {
  const errors = {}
  
  for (const [field, validationRules] of Object.entries(rules)) {
    for (const rule of validationRules) {
      const error = rule(data[field], data)
      if (error) {
        errors[field] = error
        break // Stop at first error for this field
      }
    }
  }

  return {
    isValid: Object.keys(errors).length === 0,
    errors,
  }
}

/**
 * Registration rules, the same ones the backend applies (POST /auth/register)
 */
export const REGISTER_RULES = {
  fullName: [validators.fullName],
  username: [validators.username],
  email: [validators.email],
  password: [validators.password],
  confirmPassword: [(confirmPassword, data) => validators.confirmPassword(data.password, confirmPassword)],
}

/* global process */
import { readdirSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import FormError from './FormError.jsx'
const css = readFileSync(resolve(process.cwd(), 'src/shared/forms/FormError.css'), 'utf8')

describe('FormError', () => {
  it('renders nothing without a message', () => {
    const { container } = render(<FormError message="" />)
    expect(container).toBeEmptyDOMElement()
  })

  it('shows the message', () => {
    render(<FormError message="Token no válido" id="e" />)
    expect(screen.getByText('Token no válido')).toHaveAttribute('id', 'e')
  })

  // BUG-085: errors were painted with the brand colour (--primary) instead of the error token.
  it('paints errors with the error token, not the primary colour', () => {
    expect(css).not.toMatch(/var\(--primary\)/)
    expect(css.match(/var\(--error-text\)/g)).toHaveLength(2)
  })

  // The same class used to be restyled in LoginForm.css / Input.css, and the later file won.
  it('is the only stylesheet that styles .form-error and .error-icon', () => {
    const owners = readdirSync(resolve(process.cwd(), 'src'), { recursive: true })
      .filter((file) => String(file).endsWith('.css'))
      .filter((file) => /\.(form-error|error-icon)\b/.test(readFileSync(resolve(process.cwd(), 'src', String(file)), 'utf8')))
      .map(String)
    expect(owners).toEqual(['shared/forms/FormError.css'])
  })
})

import { describe, expect, it } from 'vitest'
import { zoneLabel } from './timeZones.js'

describe('time zones', () => {
  it('labels with spaces', () => {
    expect(zoneLabel('America/Argentina/Buenos_Aires')).toBe('America/Argentina/Buenos Aires')
  })
})

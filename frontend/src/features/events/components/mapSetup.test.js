import { describe, expect, it } from 'vitest'
import { meetingIcon, myEventIcon, otherEventIcon } from './mapSetup.js'

// BUG-172: every pin is touchable on a 44 × 44 px area (UX-18), with its tip and shadow where the default pin had them
describe.each([
  ['meetingIcon', meetingIcon],
  ['myEventIcon', myEventIcon],
  ['otherEventIcon', otherEventIcon],
])('%s', (_, icon) => {
  const { iconSize, iconAnchor, shadowAnchor, className } = icon.options

  it('has a touch area of at least 44 × 44 px', () => {
    expect(iconSize[0]).toBeGreaterThanOrEqual(44)
    expect(iconSize[1]).toBeGreaterThanOrEqual(44)
  })

  it('points with the tip at the bottom centre of that area', () => {
    expect(iconAnchor).toEqual([iconSize[0] / 2, iconSize[1]])
  })

  it('keeps the shadow of the 25 × 41 px drawing under the tip', () => {
    expect(shadowAnchor).toEqual([12, 41])
  })

  it('carries the class that pads the drawing inside the area', () => {
    expect(className.split(' ')).toContain('event-pin')
  })
})

it('still tells her pins apart from the rest (T56b)', () => {
  expect(myEventIcon.options.className).toContain('event-pin--mine')
  expect(otherEventIcon.options.className).toContain('event-pin--other')
})

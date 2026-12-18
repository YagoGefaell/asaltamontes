import { describe, expect, it } from 'vitest'
import { FRAME_MAX_ZOOM, HOME_ZOOM, frameFor } from './mapFraming.js'

const at = (latitude, longitude) => ({ latitude, longitude })

describe('frameFor', () => {
  it('frames a single event at a readable zoom', () => {
    expect(frameFor([at(42.24, -8.72)], null)).toEqual({ bounds: [[42.24, -8.72], [42.24, -8.72]], maxZoom: FRAME_MAX_ZOOM })
  })

  it('frames the box of every event, ignoring those without coordinates', () => {
    const points = [at(42.24, -8.72), at(43.36, -5.85), at(null, null), at(42.1, -8.6)]
    expect(frameFor(points, at(40, -3))).toEqual({ bounds: [[42.1, -8.72], [43.36, -5.85]], maxZoom: FRAME_MAX_ZOOM })
  })

  it('opens on her zone when there are no events', () => {
    expect(frameFor([], at(42.24, -8.72))).toEqual({ center: [42.24, -8.72], zoom: HOME_ZOOM })
  })

  it('keeps the default view of Spain without events or zone', () => {
    expect(frameFor([], null)).toBeNull()
    expect(frameFor([at(null, null)], undefined)).toBeNull()
  })
})

// IANA time zones for events (D-019). The API only accepts region ids (Europe/Madrid), never fixed offsets.
// The form no longer asks for a zone: it takes the device's.

/** "America/Argentina/Buenos_Aires" -> "America/Argentina/Buenos Aires" */
export const zoneLabel = (zone) => zone.replace(/_/g, ' ')

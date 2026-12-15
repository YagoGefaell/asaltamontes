import './EventIcons.css'

// Line icons of the event card (T58b), drawn for the app like the Q1 mockups (docs/ai/design/q1/icons.svg):
// distance, terrain, pace and «Nadie se queda atrás». Decorative: the chip text says the same.
const PATHS = {
  route: (
    <>
      <circle cx="6" cy="18" r="2.5" />
      <circle cx="18" cy="6" r="2.5" />
      <path d="M8.5 18H16a3.5 3.5 0 0 0 0-7H8a3.5 3.5 0 0 1 0-7h7.5" />
    </>
  ),
  road: <path d="M8 3 4 21M16 3l4 18M12 4v3M12 10.5v3M12 17v3" />,
  track: (
    <>
      <rect x="3" y="6" width="18" height="12" rx="6" />
      <rect x="7" y="9.5" width="10" height="5" rx="2.5" />
    </>
  ),
  mountain: (
    <>
      <path d="M2.5 20 9 8l4 7 2.5-4 6 9z" />
      <path d="m7.4 11 1.6 1.3L10.6 11" />
    </>
  ),
  mixed: (
    <>
      <path d="M3 18h6l3-6 3 6h6" />
      <path d="M3 12h4M17 12h4" />
      <path d="M12 12V4" />
    </>
  ),
  clock: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l3 2" />
    </>
  ),
  heart: <path d="M12 20.5s-8-4.6-8-10.4A4.4 4.4 0 0 1 12 7.5a4.4 4.4 0 0 1 8 2.6c0 5.8-8 10.4-8 10.4z" />,
  check: <path d="m5 12.5 4.5 4.5L19 7.5" />,
  flag: <path d="M5 21V4M5 4h11l-2 4 2 4H5" />,
}


/**
 * «Ya vas»: the check inside a small filled circle, after the text, like the done steps of «Primeros pasos» (T86a).
 * Decorative: the text already says it.
 */
export function GoingCheck() {
  return (
    <span className="event-check" aria-hidden="true">
      <EventIcon name="check" className="event-check__icon" />
    </span>
  )
}

export function EventIcon({ name, className = '' }) {
  return (
    <svg className={['event-icon', className].filter(Boolean).join(' ')} viewBox="0 0 24 24" aria-hidden="true" focusable="false">
      {PATHS[name]}
    </svg>
  )
}

const LEVEL_BARS = { BEGINNER: '1', INTERMEDIATE: '2', ADVANCED: '3', ALL: 'all' }

/** Three bars, 1, 2 or 3 filled; «Todos los niveles», the three outlined (UX-2: never colour alone). */
export function LevelBars({ level }) {
  return (
    <span className={`level-bars level-bars--${LEVEL_BARS[level] ?? 'all'}`} aria-hidden="true">
      <i />
      <i />
      <i />
    </span>
  )
}

// Month calendar of Quedadas (T51b): the day of an event is decided in Madrid (D-038.2: in progress ones count on their start day)
export const CALENDAR_ZONE = 'Europe/Madrid'

const pad = (n) => String(n).padStart(2, '0')

const dayFormat = new Intl.DateTimeFormat('en-CA', { timeZone: CALENDAR_ZONE, year: 'numeric', month: '2-digit', day: '2-digit' })

/** 'YYYY-MM-DD' of an instant in Madrid. */
export function madridDayKey(date) {
  return dayFormat.format(date instanceof Date ? date : new Date(date))
}

export function currentMonth(now = new Date()) {
  const [year, month] = madridDayKey(now).split('-').map(Number)
  return { year, month: month - 1 }
}

export function shiftMonth({ year, month }, delta) {
  const d = new Date(Date.UTC(year, month + delta, 1))
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() }
}

/** Range to ask the API for a month: one day of margin each side so the Madrid offset never loses an event (bucketed afterwards). */
export function monthRange({ year, month }) {
  const day = 24 * 3600 * 1000
  return {
    from: new Date(Date.UTC(year, month, 1) - day).toISOString(),
    to: new Date(Date.UTC(year, month + 1, 1) + day).toISOString(),
  }
}

/** The 'YYYY-MM-DD' key `days` after another (calendar days, so a change of hour does not move it). */
export function shiftDayKey(key, days) {
  const [y, m, d] = key.split('-').map(Number)
  const date = new Date(Date.UTC(y, m - 1, d + days))
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`
}

export const monthPrefix = ({ year, month }) => `${year}-${pad(month + 1)}-`

/** Weeks (Monday to Sunday) of a month: arrays of 7 cells `{ key, day, inMonth }`. */
export function buildMonthGrid({ year, month }) {
  const first = new Date(Date.UTC(year, month, 1))
  const offset = (first.getUTCDay() + 6) % 7
  const total = Math.ceil((offset + new Date(Date.UTC(year, month + 1, 0)).getUTCDate()) / 7) * 7
  const cells = []
  for (let i = 0; i < total; i++) {
    const d = new Date(Date.UTC(year, month, 1 - offset + i))
    cells.push({
      key: `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`,
      day: d.getUTCDate(),
      inMonth: d.getUTCMonth() === month,
    })
  }
  const weeks = []
  for (let i = 0; i < cells.length; i += 7) weeks.push(cells.slice(i, i + 7))
  return weeks
}

/** { 'YYYY-MM-DD': [events] } keeping the order received. */
export function bucketByDay(events) {
  const buckets = {}
  for (const event of events) (buckets[madridDayKey(event.startsAt)] ||= []).push(event)
  return buckets
}

/** Today when it has events; else the next day of the month with events; else today (or the 1st in another month). */
export function defaultDay(buckets, todayKey, prefix) {
  if (buckets[todayKey]?.length) return todayKey
  const next = Object.keys(buckets).filter((k) => k.startsWith(prefix) && k > todayKey && buckets[k].length).sort()[0]
  if (next) return next
  return todayKey.startsWith(prefix) ? todayKey : `${prefix}01`
}

/** The long name of a day key ('YYYY-MM-DD'): «jueves, 19 de noviembre». */
export function dayTitle(key) {
  const [y, m, d] = key.split('-').map(Number)
  return new Intl.DateTimeFormat('es', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(new Date(Date.UTC(y, m - 1, d)))
}

export function monthLabel({ year, month }) {
  const text = new Intl.DateTimeFormat('es', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(Date.UTC(year, month, 1)))
  return text.charAt(0).toUpperCase() + text.slice(1)
}

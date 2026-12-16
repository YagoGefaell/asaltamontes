// T88 «Avisar a las apuntadas»: the templates, in the order of the sheet. The server keeps the same texts for the push.
export const NOTICE_TEMPLATES = [
  { value: 'PLACE', label: 'Cambio de lugar' },
  { value: 'RAIN', label: 'Aviso por lluvia' },
  { value: 'DELAY', label: 'Vamos con retraso' },
]

/** «Cambio de lugar: Nos vemos en la fuente», or just the template. */
export function noticeText(template, note) {
  const label = NOTICE_TEMPLATES.find((t) => t.value === template)?.label ?? 'Aviso de la organizadora'
  return note ? `${label}: ${note}` : label
}

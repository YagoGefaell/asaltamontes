# BUG-149 — Las fechas de las quedadas no llevan año

- **Estado:** resuelto (T58b, `feat/T58b-event-card`)
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; visto en la grabación del brief del 2026-11-30)
- **Área:** frontend/events
- **Tarea que lo resuelve:** T58b (fechas en lenguaje natural)
- **Detectado:** 2026-11-30, análisis de diferencias del brief (P3)

## Dónde
`frontend/src/features/events/utils/eventFormat.js`: `formatDateBadge` (día y mes) y `formatEventDateTime` (`weekday`, `day`, `month`), sin `year`.

## Qué pasa
Una quedada de marzo de 2027 se ve como «sábado, 6 de marzo», igual que si fuera de este año. Afecta a la tarjeta (perfil, comunidad, búsqueda, día del calendario) y a la ficha.

## Cómo reproducir
Crear una quedada para el año que viene y verla en el perfil o en la ficha.

## Arreglo propuesto
Añadir el año cuando no es el año en curso (en la zona del evento), en la utilidad de fechas compartida de T58b. Test con una fecha de otro año y otra de este año.

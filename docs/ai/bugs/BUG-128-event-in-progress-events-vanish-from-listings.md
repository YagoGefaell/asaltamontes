# BUG-128 — Una quedada en curso desaparece de los listados y de 'Mis quedadas' en cuanto empieza

- **Estado:** resuelto (PR `fix/bug-128-in-progress-events`)
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)
- **Decisión:** [D-038 punto 2](../DECISIONS.md)

## Dónde
`event/repository/EventSearchRepositoryImpl.java` (`startsAt >= from`, con `from` = ahora por defecto).

## Qué pasa
El filtro de fecha usa el inicio, no el fin. Una quedada que ya empezó pero no terminó (por defecto dura 12 h; una excursión o carrera de varios días puede tener `endsAt` días después) deja de salir en 'Próximas', en el mapa, en 'Mis quedadas' (`attending=me`), en el perfil de la organizadora y en la comunidad, aunque el detalle la muestra como programada (`statusAt` = SCHEDULED) y su chat sigue abierto.

## Cómo reproducir
Quedada TRIP con inicio ayer y `endsAt` mañana: no aparece en `GET /api/events?attending=me`.

## Arreglo propuesto
Si es intencionado, documentarlo en DECISIONS. Si no, filtrar por `COALESCE(endsAt, startsAt + 12h) >= from` (con índice funcional) o, al menos, para `attending=me` y `organizer=me`.

## Decisión (Yago, D-038 punto 2)
Una quedada empezada y no terminada sigue saliendo en Próximas, en el mapa y en todas las listas (Mis quedadas, perfil de la organizadora, comunidad) hasta su hora de fin, con la etiqueta «En curso». Filtro `COALESCE(endsAt, startsAt + duración por defecto) >= ahora`, con índice si hace falta y midiendo la consulta.

## Nota (2026-11-11)
Sin tocar: qué cuenta como «en curso» y si debe listarse es decisión de producto (no hay entrada en DECISIONS) y cambia índices y orden. Pregunta para Yago en la PR de BUG-126: ¿las quedadas ya empezadas y no terminadas deben aparecer en Próximas/mapa, o solo en `attending=me`/`organizer=me`?

## Resolución (2026-11-12)
Decisión de Yago: una quedada empezada y no terminada sigue en Próximas, mapa y todas las listas hasta su hora de fin, con la etiqueta «En curso». Filtro `endsAt >= ahora OR (endsAt IS NULL AND startsAt >= ahora - 12 h)`; la duración por defecto vive solo en `EventSchedule` (la usan el filtro y `statusAt`). `inProgress` en el resumen y el detalle. Migración V36: índice parcial `idx_events_ends_at` (solo quedadas con hora de fin) para la rama `endsAt >= ahora`; la rama sin fin usa `idx_events_starts_at`.

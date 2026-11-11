# BUG-128 — Una quedada en curso desaparece de los listados y de 'Mis quedadas' en cuanto empieza

- **Estado:** decidido, pendiente de implementar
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

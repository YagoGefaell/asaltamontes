# BUG-122 — Se puede cancelar o reabrir (editando la fecha) una quedada ya terminada

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`event/service/EventService.java` `cancel` (l. 302-317), `findEditable`/`update` (l. 209-276).

## Qué pasa
`cancel` solo mira `status != CANCELLED`, no si `statusAt(...) == FINISHED`. La organizadora (o una moderadora) puede cancelar una quedada que ya se celebró: pasa a CANCELLED, se publica `EventCancelled` y **todas las asistentes reciben una notificación de cancelación** y un mensaje de sistema en el chat de una quedada pasada (`closeEventsOfDeletedAccount` respeta los terminados precisamente para conservar su historia). `update` tampoco rechaza los terminados: se puede cambiar título o lugar de lo ya ocurrido y, poniendo `startsAt` en el futuro, se 'resucita' (las asistentes siguen GOING y se reinician los recordatorios).

## Cómo reproducir
1. Quedada con `endsAt` ayer. 2. `POST /api/events/{id}/cancel` como organizadora: 200, status CANCELLED, notificaciones a las asistentes.

## Arreglo propuesto
En `cancel` y `findEditable`, `ConflictException` si `statusAt(event, now) == FINISHED` ('La quedada ya ha terminado'). Decidir con Yago si la moderación necesita retirar una pasada (`cancelForModeration` podría saltarse la regla). Tests.

# BUG-191 — `endsAt` sin límite: una quedada puede quedar «En curso» durante años y nunca preguntar «¿Fuiste?»

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug-hunt events)

## Dónde
`event/service/EventService.java:125-126` y `:522-525` (solo se valida `endsAt > startsAt`), `:1764-1770` (`durationFrom` devuelve `null` si pasa de una semana pero `endsAt` se conserva). `event/maintenance/EventAttendanceJob.java:26-28` (supone «la duración máxima es una semana»).

## Qué pasa
`durationMin` está limitado a 10 080 min (una semana) en el DTO y en la BD (`ck_events_duration`), pero `endsAt` (que aceptan los clientes antiguos y cualquier llamada a la API) no tiene tope. Con `endsAt = startsAt + 2 años` y sin `durationMin`: la quedada es `inProgress` durante dos años (sale como «En curso» en listados y tarjeta), `statusAt` nunca da FINISHED, no se puede cancelar-por-terminada, y `EventAttendanceJob` solo mira eventos con `starts_at > now - 8 días`, así que con más de una semana de duración nunca se marca como celebrada ni se pregunta «¿Fuiste?». Además cuenta como «abierta» para su organizadora.

## Cómo reproducir
`POST /api/events` con `startsAt` mañana, `endsAt` dentro de dos años y sin `durationMin`. Respuesta 201; pasados 8 días de la fecha de inicio la quedada sigue en curso y nunca se celebra.

## Arreglo propuesto
Validar `endsAt <= startsAt + 7 días` (la misma cota que `durationMin`) en `create` y `applyChanges`, con `BadRequestException`.

# BUG-190 — Una fecha extrema en `startsAt`, `from` o `to` de las quedadas acaba en 500

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código; `Instant.parse("+300000-01-01T00:00:00Z")` es válido)
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug-hunt events)

## Dónde
- `event/service/EventService.java:122-126` (`create`) y `:535` (`applyChanges`): `startsAt` solo se valida como «posterior a ahora», sin tope superior; `endFrom` hace `startsAt.plus(Duration.ofMinutes(...))`.
- `event/service/EventService.java:371-375` (`search`) y los listados de usuaria/comunidad: `from` y `to` llegan tal cual a la consulta (`EventFilter.validate` solo comprueba `to >= from`).
- Contraste: `SimilarEventsService` ya protege «una fecha extrema» (`MAX_AHEAD`); el resto no.

## Qué pasa
`POST /api/events` con `"startsAt": "+999999999-12-31T23:59:59Z"` y `durationMin` lanza `DateTimeException` al sumar la duración. Con `"+300000-01-01T00:00:00Z"` (sin duración) pasa las validaciones y PostgreSQL rechaza el `timestamptz` (rango máximo, año 294276) al guardar. En ambos casos no es una excepción de dominio ni `DataIntegrityViolationException`, así que el `GlobalExceptionHandler` la trata como 500 y la manda a Sentry. Lo mismo con `GET /api/events?from=+300000-01-01T00:00:00Z` al enlazar el parámetro a la consulta.

## Cómo reproducir
Con una sesión válida: `POST /api/events` con el `startsAt` anterior (resto de campos válidos). Esperado: 400 «La fecha no es válida»; actual: 500.

## Arreglo propuesto
Acotar `startsAt` (y `endsAt`) en `create`/`applyChanges` a un máximo razonable (p. ej. hoy + 3 años, como `SimilarEventsService.MAX_AHEAD`) con `BadRequestException`, y acotar `from`/`to` en `EventService.validate`. Test de integración con una fecha extrema en cada entrada.

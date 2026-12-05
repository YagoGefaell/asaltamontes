# BUG-158 — Dos comunidades con el mismo nombre a la vez acaban en 500

- **Estado:** resuelto (PR `fix/BUG-158-name-race`)
- **Severidad:** baja
- **Confianza:** probable (carrera)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-04, `security-reviewer` de T75

## Dónde
Crear comunidad, renombrar por la propietaria y renombrar desde el panel: comprueban `existsByNameIgnoreCase` y después guardan.

## Qué pasa
Si dos peticiones con el mismo nombre llegan a la vez, las dos pasan la comprobación. El índice único de V4 rechaza la segunda con `DataIntegrityViolationException`, que hoy probablemente sale como 500 en vez de 409.

## Arreglo propuesto
Traducir esa violación del índice único del nombre a `ConflictException` («Ya existe una comunidad con ese nombre»), en el manejador global o en el propio servicio. Test: forzar la violación (insertar el nombre por JDBC entre la comprobación y el guardado, o llamar directamente al guardado) → 409.

## Resolución
Al revisarlo: no acababa en 500. `GlobalExceptionHandler` ya convertía la violación en **409**, pero con el mensaje genérico «La operación entra en conflicto con datos existentes». Ahora, si la restricción es la del nombre de comunidad (`ux_communities_name_lower` de V4, o `uk_communities_name` en bases creadas por V1), el mensaje es el mismo que da el servicio: «Ya existe una comunidad con ese nombre». Test: `GlobalExceptionHandlerLoggingTest`.

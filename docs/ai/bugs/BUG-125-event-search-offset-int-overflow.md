# BUG-125 — El listado de quedadas castea el offset a int: páginas enormes dan datos erróneos o 500

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`event/repository/EventSearchRepositoryImpl.java:75` (`.setFirstResult((int) pageable.getOffset())`).

## Qué pasa
El tamaño se limita a 50 pero el número de página no. `getOffset()` es `long` (página x tamaño); con `page=107374183&size=20` el offset es 2147483660 y el cast a `int` lo vuelve negativo: Hibernate lanza `IllegalArgumentException` (probablemente 500 en vez de página vacía). Con otros valores el cast envuelve y devuelve una página arbitraria en vez de vacía. Afecta a `/api/events`, a las quedadas de comunidad y a las de perfil.

## Cómo reproducir
`GET /api/events?page=107374183&size=20` (probable: comprobar el código real; el handler global podría traducirlo).

## Arreglo propuesto
Si `pageable.getOffset() > Integer.MAX_VALUE` devolver `Page.empty(pageable)` en `EventService.search`, o limitar `page` con 400. Revisar si otros repositorios con Criteria y `setFirstResult` repiten el patrón.

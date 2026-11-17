# BUG-131 — Dos tests de quedadas fallan cuando la BD de tests acumula más de 50 quedadas

- **Estado:** resuelto
- **Severidad:** media (rompe el CI de todas las PRs; la app no está afectada)
- **Confianza:** confirmado
- **Área:** backend/event (tests)
- **Tarea que lo resuelve:** ninguna (PR `test/` propia)
- **Detectado:** 2026-11-16, CI de #327 (PR solo de docs) en rojo en `validate-backend`

## Dónde
`backend/src/test/java/io/github/yagogefaell/asaltamontes/event/controller/EventControllerIT.java`: `communityEvents_onlyStaffCreateThem_andMembersOnlyEventsAreHiddenFromOthers` (línea 136), `listing_isSoonestFirst_andPastEventsAreFinished` (línea 201) y, sin fallar pero con el mismo problema, `cancel_*` (línea 188).

## Qué pasa
Los IT comparten un único contexto y una única BD (Testcontainers), así que las quedadas que crean otros tests se acumulan. Estos tests piden el listado **global** `GET /api/events?size=50` y buscan en él la quedada que acaban de crear. Desde que #323, #324 y #325 añadieron más tests que crean quedadas más próximas, la del test cae fuera de las 50 primeras:
- `hasItem(title)` falla (la quedada «Solo socias_…» no está en la página);
- `indexOf(sooner)` da `-1`/posición incorrecta («Expecting actual: 1730 to be less than: -1»).

El fallo depende del orden y del número de tests, no del código de la app. En `main` no se ve porque el push a `main` solo despliega; el CI de tests corre en las PRs.

El test de cancelación (`not(hasItem(title))`) pasaba **sin comprobar nada** en cuanto la quedada quedaba fuera de la página.

## Cómo reproducir
`./mvnw verify` completo sobre `main` (e59925d): 602 tests, 2 fallos en `EventControllerIT`.

## Arreglo aplicado
Acotar cada listado a lo que el test controla, con filtros que ya existen en la API:
- visibilidad de quedadas de comunidad y cancelación: `q=<título único>`;
- orden por fecha: `organizer=me` con la organizadora del test.

Así los asertos son independientes de cuántas quedadas haya en la BD y el de cancelación vuelve a comprobar algo. Regla para tests nuevos: no buscar en el listado global paginado lo que acabas de crear; filtra por algo único del test.

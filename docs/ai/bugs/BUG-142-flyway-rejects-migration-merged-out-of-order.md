# BUG-142 — El despliegue falla: Flyway rechaza una migración mergeada con número menor que otras ya aplicadas

- **Estado:** en revisión (PR de esta rama)
- **Severidad:** crítica (el despliegue de `main` no arranca el backend)
- **Confianza:** confirmado (log del run de Deploy)
- **Área:** backend (infra / Flyway)
- **Tarea que lo resuelve:** ninguna
- **Detectado:** 2026-11-18, autopilot (Deploy en rojo desde el merge de #326, 2026-11-17 08:01)

## Dónde
`application.properties` (Flyway) y `V36__event_ends_at_index.sql`.

## Qué pasa
`V37` (T24, mergeada el 11-16) se aplicó en la BD antes de que `V36` (#326, BUG-128) llegara a `main` el 11-17. Flyway valida y falla con `Detected resolved migration not applied to database: 36`; el backend no arranca y todos los deploys posteriores (V38–V42 incluidas) quedan en rojo. Producción sigue con la versión anterior o sin backend sano.

## Arreglo
`spring.flyway.out-of-order=true`: Flyway aplica V36 aunque V37 ya esté aplicada. V36 es solo un `CREATE INDEX` parcial, sin dependencias. Evita que el mismo choque se repita con PRs paralelas. Contrapartida: un orden de aplicación distinto entre entornos, aceptable mientras las migraciones sean aditivas e independientes (se mantiene el criterio de WORKFLOW).

## Cómo comprobar
Tras el merge, el Deploy de `main` termina en verde y `flyway_schema_history` contiene la 36.

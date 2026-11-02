# BUG-92 — `UserFollowCountersIT.nightlyRecount_fixesDriftedCounters` es intermitente en la suite completa

- **Estado:** resuelto (PR fix/bug-92-follow-recount-keyset). Causa real: bug de producción, paginación OFFSET sin ORDER BY mientras cada lote actualiza (y mueve en el heap) las filas recorridas; se saltaban usuarias. Ahora keyset por id.
- **Severidad:** baja (rompe el CI de forma esporádica)
- **Confianza:** probable
- **Área:** backend/tests, backend/user
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-02, falló en `./mvnw verify` completo de T27a (línea 90: esperaba `following(ana)==1` y valía 42); pasa en solitario.

## Dónde
`backend/src/test/java/io/github/yagogefaell/asaltamontes/user/controller/UserFollowCountersIT.java:90`

## Qué pasa
El test fuerza los contadores a 42 y llama a `recountCountersInBatches()`, pero el 42 sigue ahí tras el recuento. Hipótesis: el recuento por lotes procesa solo una parte de los usuarios (la BD de Testcontainers es compartida por toda la suite y tiene cientos de usuarias) o compite con otro recuento programado o asíncrono, de modo que `ana`/`bea` no entran en el lote ejecutado.

## Cómo reproducir
`./mvnw verify` completo (no siempre); en solitario pasa.

## Arreglo propuesto
Comprobar si `recountCountersInBatches()` recorre todos los usuarios o solo un lote; si recorre todos, esperar (Awaitility) a que termine cualquier recuento en curso; si solo un lote, el test debe limitar el recuento a sus usuarias.

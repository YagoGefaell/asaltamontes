# BUG-108 — `PostIT.theFeed_runsAConstantNumberOfStatements_…` falla de vez en cuando en la CI

- **Estado:** resuelto
- **Severidad:** baja (test intermitente; no es un bug de producción si la causa es la del test)
- **Confianza:** probable
- **Área:** backend/post (test)
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; puede ir junto con BUG-107, mismo fichero)
- **Detectado:** 2026-11-07, CI de la PR #262 (T29ai, solo frontend), run 42380296027. Al relanzar el job (`gh run rerun --failed`), en verde con el mismo commit.

## Dónde
`backend/src/test/java/.../post/controller/PostIT.java:392-411` y `statementsFor` (`:533`): limpia las estadísticas de Hibernate, pide el feed y lee `getPrepareStatementCount()`.

## Qué pasa
El contador de `SessionFactory` es global al contexto: cuenta cualquier sentencia preparada por cualquier hilo entre `clear()` y la lectura. Hipótesis (sin reproducir): un hilo en segundo plano del mismo contexto (listeners de notificaciones asíncronos tras crear las 25 publicaciones, `AccountPurgeJob` u otro `@Scheduled`) ejecuta SQL en esa ventana y hace que `big != small`. El log de ese run, además, muestra errores de `NotificationListener` en otros tests, lo que sugiere trabajo asíncrono en vuelo al cambiar de test.

## Cómo reproducir
No reproducido en local. Pista: ejecutar `PostIT` repetidamente en un bucle o con carga de CPU (la CI corre en un runner lento).

## Arreglo propuesto
1. Antes de `statements.clear()`, esperar a que no haya trabajo asíncrono pendiente (p. ej. `Awaitility` hasta que el contador se estabilice, o desactivar los `@Scheduled` y listeners asíncronos en el perfil de test).
2. Mejor aún: medir solo las sentencias de la petición, p. ej. con un `StatementInspector` ligado al hilo de la llamada (MockMvc es síncrono).
3. Hacer que el mensaje del fallo muestre `small` y `big`.

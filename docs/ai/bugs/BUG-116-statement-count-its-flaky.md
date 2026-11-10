# BUG-116 — Los tests que cuentan sentencias SQL fallan de vez en cuando en la CI (segundo caso: `EventAttendeePreviewIT`)

- **Estado:** resuelto
- **Severidad:** baja (test intermitente; no es un bug de producción si la causa es la del test)
- **Confianza:** probable
- **Área:** backend/test
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, junto con BUG-108)
- **Detectado:** 2026-11-09, CI de la PR #288 (BUG-085, solo front): `EventAttendeePreviewIT.preview_costsTheSameNumberOfStatements_withOneEventAndWithTwenty` falló. Se relanzó el job fallido.

## Qué pasa
Es el mismo patrón que BUG-108 (`PostIT.theFeed_runsAConstantNumberOfStatements_…`): el test limpia las estadísticas de Hibernate, hace la petición y compara el número de sentencias entre dos tamaños. Si otro hilo (listeners `@Async`, tareas `@Scheduled`) ejecuta SQL entre medias, el contador global se contamina y la comparación falla. En la misma ejecución se vio además `Could not create EVENT_JOINED notifications` en el log de `NotificationListener` (trabajo asíncrono todavía en marcha durante el test).

## Arreglo propuesto
Resolver BUG-108 y este a la vez con un helper compartido (p. ej. `StatementCounter`) que espere a que el trabajo asíncrono pendiente termine antes de limpiar las estadísticas, o que cuente solo las sentencias del hilo de la petición. Revisar los demás tests que usan `getPrepareStatementCount()`.

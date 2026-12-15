# BUG-169 — Denuncias y Verificaciones del panel nunca muestran «Cargar más»

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** probable
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-11, lectura de código durante T82

## Dónde
`frontend/src/features/admin/services/admin.service.js:14` y `frontend/src/features/admin/services/verification.service.js:14`

## Qué pasa
Los dos servicios toman `hasMore` de la respuesta (`page?.hasMore === true`), pero `GET /api/admin/reports` y `GET /api/admin/verification-requests` devuelven `CursorPageDto(items, nextBefore)`, sin `hasMore`. Así `hasMore` siempre es `false` y, con más de 20 denuncias o solicitudes pendientes, las siguientes no se pueden ver desde el panel. Los tests no lo ven porque el mock del servicio devuelve `hasMore` ya calculado.

## Cómo reproducir
Con 21 solicitudes de sello pendientes, abrir `/admin/verifications`: salen 20 y no aparece «Cargar más». Igual en `/admin/reports` con 21 denuncias abiertas.

## Arreglo propuesto
Derivar `hasMore` de `nextBefore` en los servicios (`hasMore: Boolean(page?.nextBefore)`), como hace la bandeja de peticiones de zona de T82, y un test del servicio con la forma real de la respuesta.

# BUG-184 — Paginación de fotos de quedada: error silencioso, estado obsoleto y huecos al borrar

- **Estado:** resuelto (PR #498, T89b, rama `feat/T89b-memory-card-front`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug hunt de fotos de quedada y tarjeta de recuerdo)

## Dónde
`frontend/src/features/events/components/EventPhotos.jsx` (`loadMore`, `confirmDelete`), PR #498

## Qué pasa
(1) Si `loadMore` falla, `setHasMore(false)`: desaparece el botón y no hay error ni reintento, las demás fotos quedan inaccesibles hasta recargar. (2) `loadMore` no se cancela al cambiar `event.id` (el efecto inicial sí usa `active`): una respuesta tardía de la quedada anterior se añade a la lista de la nueva. (3) Paginación por `page` con listado de más recientes primero: al borrar una foto de la primera página, la foto que pasa del inicio de la página 2 a la 1 nunca se carga si ya se cargó la página 1 (se salta un elemento).

## Cómo reproducir
(1) Cortar la red al pulsar «Cargar más». (2) Pulsar «Cargar más» y navegar a otra quedada antes de que responda. (3) Cargar página 1, borrar una foto de la página 0, cargar página 2 (índice 1): falta una.

## Arreglo propuesto
Mostrar el error con reintento y mantener `hasMore`; guardar un contador de petición/`active` por `event.id`; tras borrar, recargar desde la página 0 (o paginar por cursor opaco).

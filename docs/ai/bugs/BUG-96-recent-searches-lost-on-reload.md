# BUG-96 — Las búsquedas recientes se pierden en cada recarga

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** frontend/search
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-03, al investigar BUG-95

## Dónde
`frontend/src/main.jsx:18` → `storage.clearAppData()`; `frontend/src/features/search/hooks/useRecentSearches.js` (`asaltamontes.recentSearches`)

## Qué pasa
Misma causa que BUG-95: la limpieza de arranque borra toda clave con «asaltamontes», así que las recientes de `/search` (T29d, «se guardan en el navegador») solo duran hasta la siguiente recarga.

## Cómo reproducir
Buscar algo en `/search`, recargar: la lista de recientes sale vacía.

## Arreglo propuesto
Decidir con Yago: lo razonable es conservarlas al recargar y **borrarlas al cerrar sesión** (son de la usuaria y el dispositivo puede ser compartido). Por ejemplo, `clearAppData` solo con limpieza de credenciales antiguas al arrancar, y la completa al cerrar sesión, o una lista de claves que se conservan solo al arrancar. Toca la limpieza de Yago: proponer antes de cambiarla (D-012).

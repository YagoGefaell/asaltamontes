# BUG-96 — Las búsquedas recientes se pierden en cada recarga

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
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
Decidido con Yago (2026-11-03): conservarlas al recargar y borrarlas al cerrar sesión.
- Una lista por usuaria (`asaltamontes.recentSearches.<username>`): si la sesión caduca sin cerrar sesión y entra otra persona, no ve las de la anterior. Hasta conocer la usuaria, la lista está vacía y no se escribe nada.
- `storage.clearAppData({ keepUserData: true })` al arrancar conserva las claves de `USER_DATA_PREFIXES`; al cerrar sesión (`clearAppData()`) se borran como antes. La clave antigua sin usuaria se borra al arrancar.

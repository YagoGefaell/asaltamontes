# BUG-223 — Si falla la página siguiente desaparece lo ya cargado en las listas por número de página

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/search
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, al arreglar BUG-219

## Dónde
`frontend/src/features/search/hooks/useSearchSection.js` (`loadMore`) y quien pinta con `!error`: `Search.jsx`, `Communities.jsx`, `CommunityMembers.jsx`, `AttendedEvents.jsx`, `ProfileCommunitiesPage.jsx`, `ProfileEventsPage.jsx`

## Qué pasa
Es BUG-219 en otro hook. `loadMore` deja el fallo en el mismo `error` que la carga inicial y estas pantallas cambian la lista entera por el aviso; «Reintentar» vuelve a la primera página. Además, `loadMore` pone `hasMore` a `false` al fallar, así que no basta con cambiar la condición de las pantallas: «Cargar más» tampoco saldría.

## Cómo reproducir
«Quedadas a las que ha ido» con más de una página, cortar la red y bajar al final: la lista desaparece.

## Arreglo propuesto
Conservar `hasMore` en el hook cuando falla una página siguiente y ocultar la lista solo si `error && items.length === 0`. Test con la segunda página fallando.

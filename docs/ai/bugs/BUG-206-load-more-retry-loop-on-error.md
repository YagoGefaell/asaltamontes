# BUG-206 — «Cargar más» reintenta en bucle cuando falla la página siguiente

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/shared (visto en notificaciones)
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de notificaciones (test temporal)

## Dónde
`frontend/src/shared/hooks/useLoadMoreOnView.js:9-19`, `frontend/src/shared/ui/LoadMore.jsx:11`

## Qué pasa
El observador se desconecta mientras `loading` es `true` y se crea otro al volver a `false`. Un `IntersectionObserver` nuevo avisa de inmediato si el elemento ya está a la vista, así que tras un error (con `hasMore` todavía `true`) se vuelve a pedir la página, sin pausa ni límite, hasta que responda bien o se salga de la pantalla. El comentario de `LoadMore` supone lo contrario. Afecta a todos los listados que usan `LoadMore`.

## Cómo reproducir
Abrir Notificaciones con más de una página, cortar la red (o hacer que `?before=` devuelva 500) y bajar al final: las peticiones se encadenan. En un test con un `IntersectionObserver` que avisa al observar y una página siguiente que falla a los 40 ms, hay 14 peticiones en 600 ms en lugar de 1.

## Arreglo propuesto
Que `LoadMore` no vuelva a pedir solo después de un fallo (recibir `error` y dejar el botón, o que el hook recuerde que ya disparó hasta que el elemento salga de la vista y vuelva). Test en `useLoadMoreOnView`.

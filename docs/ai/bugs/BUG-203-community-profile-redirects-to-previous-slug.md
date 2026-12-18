# BUG-203 — La ficha de comunidad vuelve a la comunidad anterior al cambiar de slug

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/communities
- **Tarea que lo resuelve:** ninguna (PR `fix/ia-203-204`)
- **Detectado:** 2026-12-17, auditoría de UI (navegación entre dos comunidades con Playwright)

## Dónde
`frontend/src/pages/communities/CommunityProfileDetail.jsx:50-54` y `frontend/src/features/communities/hooks/useCommunityDetail.js`

## Qué pasa
Cuando cambia `slug` sin desmontar la pantalla (por ejemplo, atrás/adelante entre `/communities/a` y `/communities/b`), `useCommunityDetail` conserva el `community` de la anterior mientras carga la nueva. El efecto «Links shared before T14 carry the name» ve `community.slug !== slug` y hace `navigate(communityPath(community), { replace: true })`: devuelve a la usuaria a la comunidad anterior. Medido: a los 100 ms muestra la ficha anterior, a los 500 ms la nueva y a los 1,5 s otra vez la anterior («Trail Vigo» con «Eres capitana» en vez de «Corredoras de Madrid» con «Unirse»), y se queda así.

## Cómo reproducir
Abrir `/communities/trail-vigo`, ir a `/communities/corredoras-de-madrid` por historial (`history.pushState` + `popstate`, o atrás/adelante tras visitar ambas). Se esperaba la segunda ficha; se queda la primera. Con datos `seed`.

## Arreglo propuesto
En `useCommunityDetail`, poner `community` a `null` al cambiar `slug` (o ignorar respuestas de un `slug` distinto del actual) y en el efecto de redirección comparar solo cuando `community` corresponda al `slug` pedido por nombre (no cuando el `slug` de la URL es otro slug válido). Test con `MemoryRouter` cambiando de slug.

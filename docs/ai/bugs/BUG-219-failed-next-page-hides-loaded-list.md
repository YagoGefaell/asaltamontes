# BUG-219 — Si falla la página siguiente desaparece todo lo ya cargado (Inicio, comentarios, publicaciones del perfil)

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/posts
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de publicaciones y feed

## Dónde
`frontend/src/features/communities/hooks/useCursorList.js:54`, `frontend/src/pages/home/Home.jsx:170`, `frontend/src/features/posts/components/PostComments.jsx:170`, `frontend/src/pages/profile/ProfileSections.jsx:217`

## Qué pasa
`loadMore` deja el fallo en el mismo `error` que la carga inicial, y estas pantallas pintan la lista solo con `!error`. Un fallo al pedir la página N cambia todo lo cargado por el aviso de error; «Reintentar» recarga desde la primera y ella pierde la posición. El botón «Cargar más» para reintentar solo la página (BUG-206) tampoco se ve. El muro de comunidad no lo sufre (`error && items.length === 0`).

## Cómo reproducir
Inicio con más de una página, cortar la red y bajar al final: el feed entero desaparece. Comprobado en comentarios con un test temporal (segunda página rechazada: se ocultan los comentarios cargados y el botón); Inicio y perfil, por lectura (mismo patrón).

## Arreglo propuesto
Como en `CommunityWall`: ocultar la lista solo si `error && items.length === 0` y dejar `LoadMore` visible. Test con la segunda página fallando.

# BUG-220 — «Publica la primera» del muro de una comunidad publica en el perfil

- **Estado:** resuelto (PR `fix/BUG-220-wall-first-post-community`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/posts
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de publicaciones y feed

## Dónde
`frontend/src/pages/communities/CommunityFeed.jsx:48`, `frontend/src/pages/posts/PostCreate.jsx:35`

## Qué pasa
El botón del muro vacío enlaza a `/posts/new` sin decir la comunidad y el formulario empieza siempre en «Mi perfil». Quien no se fije en «Cambiar» publica en su perfil, firmado con su nombre, y el muro sigue vacío.

## Cómo reproducir
Como capitana, abrir una comunidad sin publicaciones, tocar «Publica la primera», escribir y «Publicar»: la publicación aparece en el perfil propio.

## Arreglo propuesto
Pasar el slug en el enlace (query o `state`) y preseleccionarlo en `PostCreate` si está entre las comunidades que puede publicar. Sin cambios de diseño.

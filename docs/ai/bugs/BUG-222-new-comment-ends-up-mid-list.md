# BUG-222 — Un comentario enviado con páginas sin cargar queda en medio de la conversación

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (test que lo reproduce en `PostComments.test.jsx`)
- **Área:** frontend/posts
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de publicaciones y feed

## Dónde
`frontend/src/features/posts/components/PostComments.jsx:129`

## Qué pasa
La lista va de antiguo a nuevo. Al enviar, el comentario se añade al final de lo cargado aunque queden páginas; al cargarlas, los comentarios anteriores aparecen debajo del suyo (el repetido se descarta y el suyo no se recoloca). Parece que respondió antes que ellas.

## Cómo reproducir
Publicación con más de 20 comentarios: abrir la hoja, enviar uno sin bajar y después bajar hasta cargar el resto.

## Arreglo propuesto
Al fusionar páginas, ordenar por `createdAt` (o mantener aparte los recién enviados hasta que no haya más páginas). Test con dos páginas.

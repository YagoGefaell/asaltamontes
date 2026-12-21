# BUG-221 — El visor de Explorar olvida el me gusta y los comentarios al volver a abrir la publicación

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** frontend/search
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de publicaciones y feed

## Dónde
`frontend/src/features/posts/components/PostCard.jsx:32`, `frontend/src/pages/search/ExploreViewer.jsx:52`, `frontend/src/features/search/hooks/useExplorePosts.js`

## Qué pasa
`PostCard` guarda me gusta y contadores solo en su estado local y no actualiza la caché `explorePosts` (5 minutos de `staleTime`). Al desmontar el visor y volver a entrar, se pinta la copia antigua: corazón vacío y contadores de antes, aunque el servidor sí los tiene.

## Cómo reproducir
Buscar, abrir una publicación de Explorar, dar me gusta, volver al mosaico y abrirla de nuevo antes de 5 minutos. Verificar con un test que monte el visor dos veces con el mismo `QueryClient`.

## Arreglo propuesto
Que `PostCard` avise del cambio (`onChange`) y el visor actualice la publicación en la caché con `setQueryData`, sin volver a pedir (el orden no debe moverse).

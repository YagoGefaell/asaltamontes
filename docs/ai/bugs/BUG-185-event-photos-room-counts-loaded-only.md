# BUG-185 — El límite de 10 fotos por persona se calcula solo con las fotos cargadas

- **Estado:** resuelto (PR #498, T89b, rama `feat/T89b-memory-card-front`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug hunt de fotos de quedada y tarjeta de recuerdo)

## Dónde
`frontend/src/features/events/components/EventPhotos.jsx` (`mineCount`/`room`), PR #498

## Qué pasa
`mineCount` cuenta `mine` solo entre las fotos de las páginas cargadas. Con más de 20 fotos en la quedada, las suyas pueden estar en páginas no cargadas: el botón no se deshabilita y se suben imágenes (`POST /api/media`) que luego el backend rechaza con 409 (`MAX_PHOTOS_PER_PERSON`), dejando uploads huérfanos hasta que los limpie la limpieza de media y mostrando un error confuso.

## Cómo reproducir
Ya con 10 fotos suyas fuera de la primera página, abrir la quedada, pulsar «Añadir fotos» y subir una: 409 «Ya has subido 10 fotos de esta quedada».

## Arreglo propuesto
Que el backend devuelva el contador propio (p. ej. `myPhotoCount` en los detalles del evento o cabecera de la lista) y usarlo para `room`; al recibir 409 al enlazar, borrar el upload o mostrar el mensaje sin más subidas.

# BUG-183 — La tarjeta de recuerdo ignora la foto elegida si no está en la primera página

- **Estado:** resuelto (PR #498, T89b, rama `feat/T89b-memory-card-front`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug hunt de fotos de quedada y tarjeta de recuerdo)

## Dónde
`frontend/src/pages/events/EventMemory.jsx` (efecto de carga, `getEventPhotosRequest(id)` y `setChosen`), rama `feat/T89b-memory-card-front` (PR #498)

## Qué pasa
`EventMemory` pide solo la primera página de fotos (20) y, si `?photo=<id>` no está en ella, `setChosen` lo sustituye en silencio por la primera foto. `EventPhotos` pagina con «Cargar más» y enlaza a `/memory?photo=<id>` desde cualquier página, así que una foto de la página 2 genera una tarjeta con otra foto. Además el selector de la tarjeta solo ofrece 20 fotos.

## Cómo reproducir
Quedada con más de 20 fotos; en el detalle, cargar más y pulsar una foto de la segunda página: la tarjeta se dibuja con la primera foto.

## Arreglo propuesto
Pasar el id elegido al backend no es posible (no hay GET de una foto); alternativa mínima: si `photo` no está en la primera página, pedir páginas hasta encontrarla (o pasar la foto por `location.state` desde `EventPhotos` con sus `urls`), y paginar el selector.

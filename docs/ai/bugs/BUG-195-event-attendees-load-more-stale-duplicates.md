# BUG-195 — «Ver todas» las asistentes: «Cargar más» pisa la lista recargada y puede duplicar personas

- **Estado:** resuelto (PR `fix/BUG-195-attendees-load-more`)
- **Severidad:** baja
- **Confianza:** probable (lectura de código)
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug-hunt events)

## Dónde
`frontend/src/pages/events/EventDetail.jsx:~125-160` (componente `Attendees`: efecto de recarga y `loadMore`).

## Qué pasa
El efecto de recarga (`refreshKey`) ignora respuestas viejas con `active`, pero `loadMore` no: si ella se apunta o sale mientras una página «Cargar más» está en vuelo, la respuesta se añade (`[...prev, ...result.items]`) a la lista ya recargada desde la página 0 y fija `page` a la antigua. Resultado: personas repetidas (claves `key={person.username}` duplicadas, aviso de React y filas dobles) o saltadas. Tampoco se deduplica por `username` si alguien sale entre páginas (desplazamiento por offset), y un fallo de `loadMore` pone `hasMore=false` sin reintento posible.

## Cómo reproducir
Con más de una página de asistentes, pulsar «Cargar más» y «Voy»/«No voy» a la vez (red lenta): la lista final contiene la página 1 añadida a una lista nueva.

## Arreglo propuesto
Guardar un contador de petición (como `useEvents`) y descartar respuestas de otra generación; deduplicar por `username` al añadir; en error, conservar `hasMore` y mostrar «Reintentar».

# BUG-129 — useEvent no descarta respuestas antiguas: navegar entre quedadas puede mostrar la equivocada

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`frontend/src/features/events/hooks/useEvent.js` (`load`, sin cancelación ni guarda por petición).

## Qué pasa
Con `/events/:id` React Router reutiliza el componente al cambiar el id (p. ej. abrir otra quedada desde una notificación). `load` no comprueba que la respuesta corresponda al id actual: si la petición del id anterior tarda más, su `setEvent` pisa a la nueva y `setLoading(false)` oculta el skeleton, mostrando una quedada con los botones de apuntarse de otra. El mismo patrón ya se corrigió en `useEvents` con `requestRef`.

## Cómo reproducir
Cambiar el id con la red lenta entre dos quedadas (o test con dos promesas resueltas en orden inverso).

## Arreglo propuesto
Guarda con contador o `AbortController` como en `useEvents`; test.

# BUG-123 — La UI no ofrece cancelar una quedada: solo se puede por API

- **Estado:** resuelto (#309, `fix/BUG-123-event-cancel-button`)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia: #309)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`frontend/src/pages/events/EventDetail.jsx`, `frontend/src/features/events/services/events.service.js` (sin `cancelEventRequest`); backend `POST /api/events/{id}/cancel` (T15a).

## Qué pasa
El backend implementa la cancelación (idempotente, con motivo, notifica y cierra el chat), pero ningún archivo del frontend llama a `/cancel`. La organizadora solo puede editar; si la quedada no se hace, solo puede dejarla con gente apuntada, y no puede salir (`leave` responde 409 'cancélalo'). El mensaje del backend manda a una acción que la UI no tiene.

## Cómo reproducir
Abrir una quedada propia: solo hay lápiz de edición, no hay acción de cancelar.

## Arreglo propuesto
Añadir `cancelEventRequest(id, reason)` y una acción 'Cancelar quedada' (menú ⋯ de la cabecera) con confirmación y motivo opcional (máx. 500, ver `CancelEventDto`); actualizar el estado con la respuesta. Pasar `/ui-review`.

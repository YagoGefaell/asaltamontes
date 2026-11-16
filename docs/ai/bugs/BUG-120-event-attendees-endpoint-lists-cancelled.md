# BUG-120 — GET /events/{id}/attendees acepta status=CANCELLED y lista a quienes se han salido

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`event/controller/EventController.java` `getAttendees` (`@RequestParam AttendeeStatus status`), `event/service/EventService.java` `getAttendees`, `event/repository/EventAttendeeRepository.java` `findAttendees`.

## Qué pasa
El parámetro `status` admite cualquier valor del enum. Con `status=CANCELLED` cualquier usuaria que vea la quedada (pública) obtiene nombre, avatar y `joinedAt` de todas las que se apuntaron y luego se salieron o fueron retiradas de la comunidad (BUG-074 las retira con motivo). La UI nunca lo muestra. `WAITLIST` lo ve igualmente cualquiera, aunque la UI solo lo pide para buscar su propia posición.

## Cómo reproducir
`GET /api/events/{id}/attendees?status=CANCELLED` con una usuaria cualquiera que vea la quedada.

## Arreglo propuesto
Aceptar solo GOING y WAITLIST (400 para CANCELLED). Valorar que WAITLIST la vea solo la organizadora/moderación y cada usuaria su propia posición (ver BUG-124).

## Actualización (2026-11-13)
La lista de espera (`status=WAITLIST`) solo responde a la organizadora; a las demás, página vacía (D-038.4). El número va en `waitlistCount` del detalle.

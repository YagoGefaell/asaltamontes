# BUG-127 — Quien se sale y se vuelve a apuntar conserva su fecha de llegada original

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)
- **Decisión:** [D-038 punto 1](../DECISIONS.md)

## Dónde
`event/service/EventService.java` `join` (reutiliza la fila CANCELLED), `event/domain/EventAttendee.java` (`joined_at` solo se pone en `@PrePersist`, `updatable = false`).

## Qué pasa
Al reapuntarse se reutiliza la fila cancelada y solo cambian `status` y `waitlistPosition`. `joinedAt` conserva la fecha de la primera vez, y los listados (`ORDER BY joinedAt`, vista previa de las 3 primeras) ordenan por 'orden de llegada' con una fecha falsa: la que se fue y volvió se cuela por delante de las demás.

## Cómo reproducir
A se apunta, B se apunta, A sale y vuelve a entrar: A sigue antes que B en `/attendees` y en los avatares de la tarjeta.

## Arreglo propuesto
Reiniciar `joinedAt` al reactivar (quitar `updatable = false`) o ordenar por una columna `status_changed_at`. Test.

# BUG-208 — Quien tiene un bloqueo con la capitana que cancela o cambia una quedada no se entera

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** probable
- **Área:** backend/notification
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de notificaciones (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/notification/service/NotificationListener.java` (`onEventUpdated`, `onEventCancelled` y las dos variantes de serie), `NotificationService.java:167-171` (filtro de bloqueos), `NotificationRepository.java` (`VISIBLE`)

## Qué pasa
Los avisos de cambio y cancelación llevan como actora a quien hizo la acción, que puede ser una capitana o moderadora distinta de la organizadora. `create` quita a las destinatarias con un bloqueo en cualquier dirección con ella, así que una asistente no recibe ni campana ni push de que la quedada se ha cancelado o ha cambiado de hora o lugar, y puede presentarse. Si el bloqueo llega después, `VISIBLE` oculta el aviso ya creado. El texto de estos avisos no nombra a la actora, igual que en `EVENT_HOST_LEFT`, que por eso va sin actora.

## Cómo reproducir
Test de integración: A organiza una quedada de una comunidad, B se apunta, la capitana C tiene bloqueada a B (o B a C), C cancela la quedada. B no tiene ninguna notificación `EVENT_CANCELLED`.

## Arreglo propuesto
Crear `EVENT_CANCELLED` y `EVENT_UPDATED` sin actora (`actorId = null`) y quitar a quien hizo la acción con `withoutActor`, como `onFirstTimerJoined`. El front ya pinta el icono de calendario cuando no hay actora.

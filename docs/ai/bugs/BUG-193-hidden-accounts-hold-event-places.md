# BUG-193 — Las cuentas suspendidas o con borrado pendiente siguen ocupando plaza en las quedadas

- **Estado:** resuelto (PR `fix/BUG-192-193-suspended-organizer-attendees`)
- **Severidad:** media
- **Confianza:** confirmado (test `InactiveAccountsInEventsIT`)
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-192-193-suspended-organizer-attendees`)
- **Detectado:** 2026-12-16, lectura de código (bug-hunt events)

## Dónde
`event/repository/EventRepository.java:76-81` (`attendee_count` solo cambia con `addToAttendeeCount`), `event/service/EventService.java:1500-1502` (`hasFreePlace`), `event/repository/EventAttendeeRepository.java:140-146` y `findAttendees` (la lista y `countWaitlist` filtran con `ActiveAccount.U`). Nada ajusta el contador al suspender o pedir el borrado (`AccountDeletionService.deactivate`); la plaza solo se libera en la purga (`closeEventsOfDeletedAccount`, tras el periodo de gracia).

## Qué pasa
`attendeeCount` y las plazas cuentan a las usuarias con `deletion_requested_at` o suspensión vigente, pero la lista de asistentes, la vista previa y `waitlistCount` las ocultan. Una quedada de 10 plazas con 3 cuentas así dice «10/10», lista 7 personas y manda a la lista de espera a quien se apunta; la plaza no se libera hasta la purga (semanas) y, con suspensión permanente, nunca. El comentario de `countAttended` ya asume que `attendeeCount` es «active accounts only, like attendeeCount», lo que no es cierto.

## Cómo reproducir
Quedada con `capacity = 2`, organizadora + una asistente; la asistente pide borrar su cuenta (o se suspende). Una tercera se apunta: queda en WAITLIST y la ficha dice 2/2 con una sola persona visible.

## Arreglo propuesto
Al desactivar/suspender, cancelar su plaza en las quedadas abiertas (`cancelAttendance`, promoviendo la lista de espera) y devolverla al recuperar la cuenta solo si hay hueco; o, como mínimo, contar las plazas con `ActiveAccount` en `hasFreePlace`. Validar con Yago cuál prefiere (recuperar la cuenta ¿devuelve su plaza?).

## Resolución
Al suspenderla (`AdminReportService.suspend`, desde una denuncia o desde el panel) o al pedir el borrado (`AccountDeletionService.deactivate`) se publica `AccountDeactivated` y `EventService.onAccountDeactivated` la saca de las quedadas abiertas a las que va, espera o «puede que sí» (`cancelAttendance`: libera la plaza, promueve la lista de espera y la saca del chat), como ya hacía la purga. Así `attendee_count`, el aforo y la lista de espera coinciden con lo que se ve. Recuperar la cuenta o acabar la suspensión no devuelve las plazas (como al desbloquear): se vuelve a apuntar si hay sitio. Las filas que ya estuvieran así antes del arreglo no se corrigen solas (las de borrado pendiente se liberan en la purga).

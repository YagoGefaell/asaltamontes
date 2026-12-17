# BUG-192 — Las quedadas de una organizadora suspendida siguen en los listados y se puede apuntar uno a ellas

- **Estado:** resuelto (PR `fix/BUG-192-193-suspended-organizer-attendees`)
- **Severidad:** media
- **Confianza:** confirmado (test `InactiveAccountsInEventsIT`)
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-192-193-suspended-organizer-attendees`)
- **Detectado:** 2026-12-16, lectura de código (bug-hunt events)

## Dónde
- `event/repository/EventSearchRepositoryImpl.java:498-499` (`visibleTo`) y `:134` (`upcomingNear`): solo excluyen `deletionRequestedAt`.
- `event/service/EventService.java:1598-1601` (`canViewIgnoringBan`): idem.
- Contraste: `event/service/PublicEventService.java:67-70` sí excluye `isSuspended()` («not open to the whole internet») y `withAttendeePreviews` oculta a las suspendidas (BUG-126).

## Qué pasa
Una cuenta suspendida (permanente o hasta una fecha) deja de poder iniciar sesión y su perfil da 404, pero sus quedadas publicadas siguen en `GET /api/events`, en «Próximas cerca de ti», en el mapa y en el detalle, con su nombre de usuaria, y otras usuarias pueden apuntarse. La organizadora no puede cancelarla ni contestar, el chat queda sin ella, y las series siguen generando ocurrencias (`mayGenerate` «espera», no las acaba). El enlace público ya está cerrado, así que la app y el enlace se contradicen.

## Cómo reproducir
Suspender a una organizadora con una quedada futura pública (`suspended_permanently = true`) y, con otra cuenta, consultar `GET /api/events` y `GET /api/events/{id}`: sigue visible y `POST /join` devuelve 200. `GET /q/{id}` da 404.

## Arreglo propuesto
Decidir la regla (sugerencia: oculta mientras dure la suspensión, como la cuenta pendiente de borrado, T24c) y aplicarla en un solo sitio: `visibleTo`, `upcomingNear`, `canViewIgnoringBan` y `EventRepository.canView`. Para suspensión permanente, además, cancelarlas como en `closeEventsOfDeletedAccount`. Test: listado, detalle y join con organizadora suspendida.

## Resolución
Mismo criterio que el enlace público (`UserAccount.isSuspended()`) y que la cuenta pendiente de borrado (T24c): mientras dure la suspensión, sus quedadas no salen en el buscador, el mapa, «Próximas cerca de ti», las pasadas de una comunidad ni el detalle, y no se puede una apuntar (404). Al acabar o levantarse la suspensión vuelven solas. Se aplica en `visibleTo`, `upcomingNear` y `canViewIgnoringBan`. `EventRepository.canView` (chat de la quedada) se deja como con T24c: quien ya estaba dentro conserva el chat. No se cancelan las de una suspensión permanente (una suspensión «permanente» se puede levantar): pendiente de que Yago decida si lo quiere.

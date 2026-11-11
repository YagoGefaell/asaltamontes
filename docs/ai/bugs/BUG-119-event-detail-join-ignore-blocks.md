# BUG-119 — Abrir, apuntarse o descargar el .ics de una quedada ignora los bloqueos

- **Estado:** resuelto (#310, `fix/bug-119-event-detail-join-ics-blocks`)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia: #310)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`event/service/EventService.java` `findVisible`/`canView` (usados por `get`, `calendar`, `join`, `leave`, `cancel`, `getAttendees`); contraste con `event/repository/EventSearchRepositoryImpl.java` (predicado D-022).

## Qué pasa
El listado oculta las quedadas de usuarias bloqueadas en cualquier dirección (D-022, BUG-076), pero `findVisible` solo mira visibilidad y pertenencia a la comunidad, nunca `BlockService`. Quien fue bloqueada por la organizadora (o la bloqueó) puede abrir la quedada por su UUID (enlace compartido, notificación antigua), ver descripción y punto de encuentro, y **apuntarse**: la organizadora recibe la notificación y vuelve a compartir plaza y chat con ella. `searchByOrganizer` sí responde 404 en ese caso, así que el comportamiento es incoherente.

## Cómo reproducir
1. A bloquea a B. A organiza una quedada pública.
2. B hace `GET /api/events/{id}` con el UUID: 200. `POST /api/events/{id}/join`: 200 y B queda GOING (y entra en el chat de la quedada).

## Arreglo propuesto
En `findVisible` (y en el `canView` de `join`, que ya se repite con el lock) lanzar `NotFoundException` si `blockService.isBlockedEitherWay(user, organizer)`. La moderación de la comunidad no debería perder acceso por un bloqueo personal (D-026): no aplicarlo a quien sea staff. Tests: detalle, join y .ics con bloqueo en ambas direcciones.

# BUG-181 — Una solicitud de unión pendiente sobrevive cuando la comunidad pasa a pública o ella entra por otro camino

- **Estado:** resuelto (PR `fix/BUG-181-orphan-join-request`: al pasar a PUBLIC se borran las solicitudes pendientes sin aviso ni enfriamiento; `/join` en una pública borra la suya si queda alguna)
- **Severidad:** baja
- **Confianza:** confirmado (tests `CommunityModerationIT.goingPublic_*` y `joiningAPublicCommunity_*` fallaban antes del arreglo)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, bug-hunt de `community` (lectura de código)

## Dónde
`community/service/CommunityModerationService.java` (`update`, rama `visibility`) y `community/service/CommunityService.java` (`joinCommunity`, rama pública)

## Qué pasa
Las solicitudes solo se borran al decidirlas o retirarlas (`deleteRequest` en `decide` y `leaveCommunity`). Dos caminos las dejan huérfanas:

1. La propietaria cambia la comunidad de PRIVATE a PUBLIC: las solicitudes pendientes no se resuelven. Las solicitantes siguen con `requested = true` en el detalle y en `/me/pending` (`findMine`), y las moderadoras las siguen viendo en «Solicitudes».
2. Una usuaria con solicitud pendiente entra después con `POST /join` a una comunidad ya pública: se crea el miembro, pero su solicitud queda; ve «pendiente» en `/me/pending` siendo miembro, y la moderadora puede «aceptarla» (el servidor solo borra la fila, sin ningún efecto, y registra `REQUEST_APPROVED` y notifica «aceptada»).

## Cómo reproducir
1. Comunidad privada; B solicita unirse (202).
2. La propietaria la pasa a PUBLIC (`PATCH visibility`).
3. `GET /api/communities/me/pending`: B sigue con la solicitud. Si B hace `POST /join` (201), la solicitud sigue ahí.

## Arreglo propuesto
En `update`, al pasar a PUBLIC, aprobar en bloque las solicitudes pendientes (o borrarlas con aviso, según producto; confirmar con Yago) en la misma transacción. En `joinCommunity` (rama pública), llamar a `joinRequestRepository.deleteRequest(communityId, userId)` antes de insertar el miembro. Test para ambos.

## Resolución
Se elige lo conservador: **borrar** las solicitudes al pasar a PUBLIC, en la misma transacción y bajo el bloqueo de la fila, sin dar de alta a nadie ni notificar (no es una aceptación ni un rechazo, así que tampoco cuenta para el enfriamiento). Cada solicitante vuelve a ver «Unirme» y entra con un toque. Pendiente de Yago: ¿prefiere aceptarlas en bloque (alta + aviso «aceptada»)?

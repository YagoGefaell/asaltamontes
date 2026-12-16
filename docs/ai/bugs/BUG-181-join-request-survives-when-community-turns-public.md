# BUG-181 — Una solicitud de unión pendiente sobrevive cuando la comunidad pasa a pública o ella entra por otro camino

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable (lectura de código; falta comprobar cómo lo pinta la UI)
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

# BUG-181 — Una solicitud de unión pendiente sobrevive cuando la comunidad pasa a pública o ella entra por otro camino

- **Estado:** resuelto (PR #493 `fix/BUG-181-orphan-join-request`: al pasar a PUBLIC se aceptan las solicitudes pendientes como si las aceptara la propietaria; `/join` en una pública borra la suya si queda alguna)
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
Decisión de Yago: al pasar a PUBLIC se **aceptan** todas las solicitudes pendientes en la misma transacción y bajo el bloqueo de la fila (el mismo que toma `/join`), con el flujo de aceptar de siempre: alta como miembro (silenciada si tenía silencio), contador, `REQUEST_APPROVED` en el registro y aviso «aceptada». Van por lotes de 200. Las de cuentas no activas (en borrado, suspendidas), que ninguna moderadora ve en la lista, se borran sin más. Si entra ella por `/join` en una pública con una solicitud que le quedara, la solicitud se borra (ya es miembro: queda resuelta sin duplicar el alta ni avisar).

# BUG-182 — Fusionar una comunidad privada en una pública le pasa solicitudes que ya no se pueden decidir con sentido

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable (lectura de código)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-182-merge-public-requests`)
- **Detectado:** 2026-12-16, al arreglar BUG-181

## Dónde
`community/service/CommunityMergeService.java` (`UPDATE community_join_requests SET community_id = :keep ...`)

## Qué pasa
Al fusionar, las solicitudes pendientes de la absorbida se mueven a la que queda aunque esta sea PUBLIC. Es el mismo caso que BUG-181 (solicitud huérfana en una pública) por otro camino: la solicitante la ve «pendiente» en `/me/pending` y las capitanas la ven en «Solicitudes» hasta que alguien la decide o ella entra por `/join` (desde BUG-181, entrar ya la borra).

## Cómo reproducir
1. A privada con una solicitud pendiente de B; C pública.
2. Fusionar A en C desde el panel.
3. `GET /api/communities/me/pending` como B: sigue la solicitud, ahora en C.

## Arreglo propuesto
Si la que queda es PUBLIC, aceptar las solicitudes de la absorbida en lugar de moverlas, como hace BUG-181 al pasar a pública (decisión de Yago: aceptar en bloque). Test en `CommunityMergeIT`.

## Resolución
Solo se llega con solicitudes que ya estaban en una pública antes de BUG-181 (absorbida pública): fusionar una privada en una pública lo impide `requireNoExposure` (409), así que el paso 1 de «Cómo reproducir» no es el camino real. Si la que queda es PUBLIC, `CommunityMergeService.merge` acepta en bloque las solicitudes que trae, con el mismo `acceptAllRequests` de BUG-181, en nombre de su propietaria (el aviso «aceptada» no muestra el panel; si no tuviera propietaria, en el de la administración). La vista previa cuenta esas solicitudes en `memberCountAfter`. Entre privadas se siguen moviendo pendientes. Tests en `CommunityMergeIT`.

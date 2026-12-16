# BUG-182 — Fusionar una comunidad privada en una pública le pasa solicitudes que ya no se pueden decidir con sentido

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable (lectura de código)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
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
Si la que queda es PUBLIC, borrar las solicitudes de la absorbida en lugar de moverlas (lo mismo que hace BUG-181 al pasar a pública), o darlas de alta si Yago decide aceptar en bloque. Test en `CommunityMergeIT`.

# BUG-161 — Unirse o publicar justo mientras se fusiona deja filas en la comunidad absorbida

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-07, `security-reviewer` en la PR de T66 (lectura de código)

## Dónde
`community/service/CommunityService.java` (`joinCommunity`, `requestToJoin`) y `post/service/PostService.java` (crear en una comunidad), frente a `community/service/CommunityMergeService.java` (`merge`).

## Qué pasa
Unirse, pedir unión y publicar resuelven la comunidad (`findIdByPublicId`/`findIdBySlug`, ya filtran las fusionadas) pero no bloquean su fila. Una petición que la resolvió antes del commit de la fusión inserta después: queda una miembro, una solicitud o una publicación en la cáscara vacía, invisibles y con contadores que no cuadran. Como `community_members` no tiene `ON DELETE CASCADE`, borrar después la comunidad conservada (que borra la cáscara en cascada, V55) fallaría por la FK. No da acceso a nada: quien queda en la cáscara no está en la conservada.

La ventana es de milisegundos y la fusión es una operación puntual de la administración.

## Cómo reproducir
Test concurrente: un hilo une a una usuaria a la absorbida y otro fusiona; con un punto de espera tras `findIdByPublicId`, la fila queda en la absorbida.

## Arreglo propuesto
Tomar en unirse y publicar un bloqueo compartido de la fila con `merged_into_id IS NULL`, como hace ya crear una quedada (`findForShareByPublicId`).

## Resolución
- Unirse y pedir unión ya tomaban el bloqueo compartido desde BUG-152 (`joinCommunity` → `findForShareByPublicId`; `requestToJoin` es privado y se llama bajo ese bloqueo).
- Publicar en una comunidad: `PostService.create` resuelve la comunidad con `findForShareBySlug` (nuevo, `FOR SHARE` con `merged_into_id IS NULL AND deleted_at IS NULL`).
- Pedir el sello: `CommunityVerificationService.request` ya bloqueaba la fila (`lockById`), pero no volvía a comprobarla; ahora da 404 si la comunidad se fusionó o se borró mientras esperaba.
- Revisados y sin cambio: crear quedada (ya bloquea, T94), aprobar solicitudes, silenciar y expulsar (bloquean las filas de `community_members`, que la fusión mueve: tras su commit no encuentran nada y dan 404).
- Test: `CommunityMergeRaceIT` mantiene abierta la fusión (o el borrado) sobre la fila y comprueba que la petición espera y acaba en 404 sin dejar filas en la absorbida.

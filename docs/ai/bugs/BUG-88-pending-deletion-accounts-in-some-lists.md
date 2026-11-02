# BUG-88 — Cuentas con borrado pendiente aparecen en listados que T24c no filtra

- **Estado:** parcialmente resuelto (listados públicos; quedan chats, bloqueadas, notificaciones, log de moderación y contadores)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

## Dónde
Solicitudes de unión a comunidad (`CommunityJoinRequestRepository`), solicitudes de seguimiento (`FollowRequestRepository`), lista de chats y remitente de mensajes (`ConversationRepository`, `MessageRepository`), lista de bloqueados (`UserBlockRepository`), actor de notificaciones, log de moderación de comunidad y contadores de seguidoras ajenas.

## Arreglo propuesto
`deletionRequestedAt IS NULL` en esos JPQL, o proyectar «Usuaria eliminada» en los chats y mensajes que se conservan.

## Cuentas suspendidas (hallazgo del security-reviewer de #180)
Las cuentas **suspendidas** (permanente o con `suspended_until` futuro) tampoco deben aparecer en listados públicos: búsqueda de usuarias (`searchUsersByUsername`/`searchAllUsers`), sugerencias, miembros de comunidad, seguidoras/seguidos, asistentes de quedadas, solicitudes de seguimiento y de unión.

## Resolución parcial
Constante `ActiveAccount.U` (`user/repository`), criterio único de «cuenta activa» en JPQL (alias `u`): sin borrado pedido, sin purgar y sin suspensión vigente. Aplicada en los listados anteriores. Test: `InactiveAccountsInListsIT`.
Pendiente (otra PR): chats y remitente de mensajes (proyectar «Usuaria eliminada»), lista de bloqueadas propia, actor de notificaciones, log de moderación, contadores ajenos.

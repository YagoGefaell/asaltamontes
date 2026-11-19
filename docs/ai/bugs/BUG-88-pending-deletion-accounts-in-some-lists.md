# BUG-88 — Cuentas con borrado pendiente aparecen en listados que T24c no filtra

- **Estado:** parcialmente resuelto (listados públicos; actor de notificaciones; quedan chats, bloqueadas, log de moderación y contadores)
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
Pendiente (otra PR): chats y remitente de mensajes (proyectar «Usuaria eliminada»), lista de bloqueadas propia, log de moderación, contadores ajenos.

**Actor de notificaciones (PR `fix/BUG-88b-inactive-actors-in-notifications`):** se ocultan al leer, igual que con un bloqueo (`NotificationRepository.VISIBLE`, también el contador de no leídas), las de una actora con borrado pendiente o suspendida; vuelven si recupera la cuenta. En las agrupadas, la fila sigue mientras alguna de sus últimas actoras esté activa, y solo se muestran las activas (`findActors`). No se borra nada.

## Pendientes fuera de alcance (revisión de seguridad de #186)
- Autores de posts (`PostQueryRepository` ~92) y de comentarios (~190), y participantes de conversación (`ConversationParticipantRepository` ~68): solo filtran `deletionRequestedAt` (ni `deletedAt` ni suspensión).
- Dueño del perfil en `findFollowersByUsername`/`findFollowingByUsername` (`UserFollowRepository` 65, 91): solo se filtra por borrado. El perfil de una suspendida (`findVisibleByUsernameIgnoreCase`, solo filtra borrado) sigue devolviendo 200.

## Decisiones para Yago
- Contadores denormalizados (`followersCount`, `followingCount`, `memberCount`) ya no cuadran con las listas: aceptar y documentar, o calcular con `ActiveAccount.U`.
- Moderación sin visibilidad de miembros suspendidas (`findMembersExcept`).
- Zona horaria: `CURRENT_TIMESTAMP` (BD) vs `LocalDateTime.now()` (JVM); mejora opcional pasar `:now`.

# BUG-88 — Cuentas con borrado pendiente aparecen en listados que T24c no filtra

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

## Dónde
Solicitudes de unión a comunidad (`CommunityJoinRequestRepository`), solicitudes de seguimiento (`FollowRequestRepository`), lista de chats y remitente de mensajes (`ConversationRepository`, `MessageRepository`), lista de bloqueados (`UserBlockRepository`), actor de notificaciones, log de moderación de comunidad y contadores de seguidoras ajenas.

## Arreglo propuesto
`deletionRequestedAt IS NULL` en esos JPQL, o proyectar «Usuaria eliminada» en los chats y mensajes que se conservan.

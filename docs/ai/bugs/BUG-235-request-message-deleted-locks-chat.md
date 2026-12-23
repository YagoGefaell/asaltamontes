# BUG-235 — Borrar el único mensaje de una solicitud deja el chat bloqueado para siempre

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/chat
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-23, bug hunt de solicitudes de mensaje (lectura de código)

## Dónde
- `backend/src/main/java/io/github/yagogefaell/asaltamontes/message/service/MessageService.java`, `deleteMessage` y `refreshLastMessage` (no tocan `request_message_sent`).
- `MessageRequestService.beforeSend` y `ConversationParticipantRepository.useRequestMessage` (`requestMessageSent = false` es la condición para poder enviar).
- `ConversationRepository.findRequestsForUser` / `ConversationParticipantRepository.countPendingRequests` (exigen `c.lastMessageAt IS NOT NULL`).

## Qué pasa
El único mensaje de una solicitud gasta `request_message_sent = true`. Si la autora lo borra (o la moderación lo quita), `refreshLastMessage` deja `last_message_at = NULL`: la solicitud desaparece de la lista y del contador de la destinataria, así que ella no puede aceptarla. La autora, a su vez, recibe 403 «Podrás escribir más cuando acepte tu mensaje» al intentar escribir de nuevo. El estado sigue `PENDING` (no `DELETED`), de modo que los 30 días de veto no se activan y el chat queda muerto indefinidamente, sin salida para ninguna de las dos.

## Cómo reproducir
Test de integración: A (desconocida) abre chat con B (`dm_policy = EVERYONE`) y envía un mensaje; A lo borra con `DELETE /api/conversations/{id}/messages/{msg}` (204); `GET /api/conversations/requests` de B devuelve vacío y A, al enviar otro mensaje, recibe 403.

## Arreglo propuesto
En `deleteMessage`/`removeForModeration`, si la conversación queda sin mensajes de usuaria y la destinataria sigue en `PENDING`, poner `request_message_sent = false` (una sentencia, en la misma transacción), de modo que A pueda reenviar. Alternativa: calcular «ya usó su mensaje» con `EXISTS` sobre `messages` en lugar de un flag.

# BUG-188 — Al abrir un chat privado, el estado «silenciado» se pierde si tu username tiene mayúsculas

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-187-188-private-chat-case`)
- **Detectado:** 2026-12-16, bug-hunt del chat (lectura de código)

## Dónde
`message/service/MessageService.java:256` y `message/repository/ConversationParticipantRepository.java:~129` (`findByConversationIdAndLowerUsername`: `LOWER(p.user.username) = :username`).

## Qué pasa
La query compara el username en minúsculas de BD con el parámetro, pero `getPrivateConversation` le pasa `currentUsername` tal cual viene del principal (con su capitalización real). Para una usuaria `Ana_Trail` nunca coincide: `orElse(NOT_MUTED)` devuelve siempre «no silenciado» en `GET /conversations/private/{u}` y `POST /private`, aunque tenga el chat silenciado (D-049). La UI muestra el chat como no silenciado al abrirlo desde un perfil y el botón de silenciar hace lo contrario de lo esperado.

## Cómo reproducir
1. Usuaria con username `Ana_Trail`; silencia el chat privado con B (`PUT /{id}/mute`).
2. `GET /api/conversations/private/B`: `mute` sale como no silenciado.

## Arreglo propuesto
Buscar el participante por id (`findByConversationIdAndUserId`, ya existe) o pasar `currentUsername.toLowerCase(Locale.ROOT)`. Test con username con mayúsculas.

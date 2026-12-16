# BUG-187 — Abrir un chat privado escribiendo el usuario con otras mayúsculas crea un chat duplicado

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-187-private-chat-case-duplicates`)
- **Detectado:** 2026-12-16, bug-hunt del chat (lectura de código)

## Dónde
`message/repository/ConversationRepository.java:49-57` (`findPrivateConversation`: `p1.user.username = :user1 AND p2.user.username = :user2`) y `message/service/MessageService.java:253-292` (`getPrivateConversation` / `createOrGetPrivateConversation`).

## Qué pasa
Los usernames son únicos sin distinguir mayúsculas (`ux_users_username_lower`) y admiten mayúsculas (`USERNAME_PATTERN`). `createOrGetPrivateConversation` carga a la otra con `findByUsernameIgnoreCase`, pero busca el chat existente con el texto crudo de `request.username()` y una comparación sensible a mayúsculas. Si la usuaria se llama `Maria` y la petición trae `maria` (o `MARIA`), no encuentra el chat ya existente y crea otro. Resultado: dos chats privados entre las mismas dos personas, mensajes repartidos y no leídos duplicados. Además `GET /api/conversations/private/{username}` devuelve 404 con otra capitalización. Tampoco hay restricción única por pareja, así que dos `POST /private` simultáneos (doble toque, dos dispositivos) también duplican (probable).

## Cómo reproducir
1. A abre chat con `Maria` (queda creado).
2. A hace `POST /api/conversations/private {"username":"maria"}`: devuelve un `conversationId` distinto.

## Arreglo propuesto
Comparar con `LOWER(...)` (o usar los ids de `me`/`other` ya cargados: `findPrivateConversationBetween(idA, idB)`). Para la carrera, bloquear la pareja (advisory lock sobre el par de ids ordenado) o añadir clave única de pareja en una migración. Test en `ConversationControllerIT` con distinta capitalización.

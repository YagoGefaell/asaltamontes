# BUG-189 — Enviar mensajes por el chat (privado, grupo, comunidad) no tiene límite de frecuencia

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-189-chat-send-rate-limit`)
- **Detectado:** 2026-12-16, bug-hunt del chat (lectura de código)

## Dónde
`message/controller/ChatController.java:41` (`/chat.send`) → `message/service/MessageService.java:107` (`processIncomingMessage`). Solo `EventChatService.requireCanWrite` llama a `limiter.eventMessage` (`EventChatService.java:180`).

## Qué pasa
Cualquier miembra de un chat privado, grupo o chat de comunidad puede mandar mensajes a la velocidad que permita el socket. Cada mensaje hace: varias lecturas, INSERT, UPDATE de la conversación, `UPDATE ... FOR UPDATE` de todos los participantes (hasta 100 en grupo, más en comunidades, BUG-073), difusión WebSocket a todos y push. Una cuenta (o un script con un token válido) puede saturar la BD, inundar a un grupo/comunidad y disparar pushes. Los chats de quedada sí están limitados (20/min); el resto no.

## Cómo reproducir
Con un token, enviar 1000 `SEND /app/chat.send` en un bucle a un grupo de 100: todos se guardan y se difunden.

## Arreglo propuesto
Un `limiter.chatMessage(userId)` en `processIncomingMessage` (p. ej. 60/min, configurable en `RateLimitProperties`, 429 vía `TooManyRequestsException`, que `ChatController` ya devuelve por `/queue/errors`). Test en `MessageServiceIT`.

## Resolución
`ChatController` (`/chat.send`) llama a `UserActionLimiter.chatMessage(userId)` antes de procesar el mensaje: 60 envíos por minuto y usuaria a cualquier chat (`asaltamontes.rate-limit.chat-messages-per-minute`), contando todos los intentos; por encima, error en `/user/queue/errors` y el mensaje no se guarda. En el controlador y no en `processIncomingMessage` para no limitar al sembrado de datos de desarrollo. Los chats de quedada conservan además su límite propio (20/min). Tests: `ChatControllerTest`, `ChatRateLimitIT`.

# BUG-162 — Los mensajes que llegan en directo pierden el avatar y el nombre de su autora

- **Estado:** resuelto (`fix/BUG-162-live-message-author`)
- **Severidad:** baja
- **Confianza:** probable (lectura de código)
- **Área:** frontend/messages
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-08, lectura de código al arreglar BUG-148

## Dónde
`frontend/src/features/messages/components/conversations.provider.jsx`, `handleNewMessage`: el mensaje que se guarda en `chatMessages` copia solo algunos campos del que llega por WebSocket.

## Qué pasa
El servidor manda en directo `senderAvatarUrl` y `senderFullName` (T29q), pero el cliente no los guarda. En un grupo abierto, el bloque de un mensaje que acaba de llegar sale con la inicial en lugar de la foto, y el nombre accesible del avatar es el nombre de usuaria y no el nombre completo. Al volver a abrir el chat, el historial los trae bien.

## Cómo reproducir
Ana y Bea (con foto) en un grupo. Ana lo tiene abierto y Bea escribe: Ana ve la inicial de Bea en vez de su foto hasta que vuelve a entrar en el chat.

## Arreglo propuesto
Guardar también `senderAvatarUrl` y `senderFullName` en `handleNewMessage`, con un test del provider.

# BUG-100 — Carrera al borrar mensajes: la vista previa del chat puede quedarse con un mensaje borrado

- **Estado:** resuelto (fix/BUG-100-last-message-preview-race: bloqueo de la fila de la conversación al borrar)
- **Severidad:** media
- **Confianza:** probable
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-05, revisión de seguridad (`security-reviewer`) de #227 (T29ad, D-030), ya mergeada

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/message/service/MessageService.java` (`deleteMessage`, `removeForModeration`, `refreshLastMessage`) y `message/repository/ConversationRepository.java` (`replaceLastMessage`).

## Qué pasa
`refreshLastMessage` primero lee el último mensaje con un SELECT normal (READ COMMITTED). Después lo escribe con `replaceLastMessage`, un UPDATE sin condición. Entre las dos operaciones no bloquea la fila de `conversations`. Además se llama en cada borrado, aunque el mensaje borrado no fuera el que se ve en la lista de chats.

El fallo ya existía para la moderación. D-030 deja borrar a cualquier participante de cualquier chat, así que ahora es mucho más fácil que ocurra:

- **Fuga de privacidad.** En un grupo, Ana y Bea borran a la vez los dos últimos mensajes (M1 de Ana, el más reciente, y M2 de Bea). Cada transacción lee como último el mensaje que la otra está borrando, porque aún no se ha confirmado ese borrado. La que escribe la última deja en `conversations` la vista previa de M1. Los dos mensajes están borrados, pero la lista de chats de todas las participantes sigue mostrando el texto de M1 con Ana como remitente, hasta que llegue otro mensaje.
- **Vista previa desordenada.** Ana borra un mensaje antiguo mientras Bea envía N. `sendMessage` escribe N con `updateLastMessage`, que es condicional. El `replaceLastMessage` del borrado espera al bloqueo y escribe encima el mensaje anterior. La vista previa queda desfasada y `lastMessageAt` retrocede, así que el chat baja en la lista.

## Cómo reproducir
Hay que empezar por un IT de concurrencia: dos hilos borran a la vez, cada uno el suyo, los dos últimos mensajes de un grupo, sincronizados con un `CountDownLatch`. Después, `lastMessage` de la conversación debe ser el tercer mensaje más reciente o `null`, nunca el texto de uno borrado. Un segundo caso: borrar un mensaje antiguo mientras se envía uno nuevo no debe hacer retroceder `lastMessageAt`.

## Arreglo propuesto
- Bloquear la fila de la conversación al principio de `deleteMessage` y `removeForModeration`, antes de leer el último mensaje. Por ejemplo, con `@Lock(PESSIMISTIC_WRITE)` en una consulta del id o con `SELECT … FOR UPDATE`. El segundo borrado espera, y su siguiente sentencia ya ve el borrado del primero.
- Recalcular la vista previa solo si el mensaje borrado era el que se mostraba (condición sobre `lastMessageAt` o equivalente). Así un borrado de un mensaje antiguo no pisa un envío simultáneo.

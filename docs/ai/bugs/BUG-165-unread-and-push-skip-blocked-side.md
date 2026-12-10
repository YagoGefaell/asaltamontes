# BUG-165 — El contador de no leídos y el push de la bloqueada no cuentan los mensajes de quien la bloqueó

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable (lectura de código)
- **Área:** backend/chat
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, si Yago decide cambiarlo)
- **Detectado:** 2026-12-08, lectura de código al arreglar BUG-163

## Dónde
- `backend/src/main/java/io/github/yagogefaell/asaltamontes/message/repository/ConversationParticipantRepository.java`, `incrementUnreadExceptSender`: no suma a quien tenga un bloqueo con la autora **en cualquier dirección** (BUG-078).
- `frontend/src/features/messages/components/conversations.provider.jsx`, `handleNewMessage`: suma +1 en local sin excepciones.
- `backend/src/main/java/io/github/yagogefaell/asaltamontes/push/service/PushDispatcher.java`, `dispatchChatMessage`: quita del push a quien tenga un bloqueo con la autora en cualquier dirección (T13).

## Qué pasa
A y B están en un grupo y A bloquea a B. B sigue viendo los mensajes de A con normalidad (D-022.6), y desde BUG-163 también recibe el banner. Pero esos mensajes no le suben el contador de no leídos (`unreadCount` en `GET /api/conversations`) ni le llegan por push. Si B compara cómo cambia su contador cuando escribe A y cuando escribe otra persona, puede deducir que A la ha bloqueado, lo que va contra D-022.2. Además, la app (`conversations.provider.jsx`, `handleNewMessage`) suma +1 en local con cada mensaje que llega. Con el siguiente `refreshChats()` o al recargar, el contador vuelve a bajar, cosa que con una tercera no pasa, así que la diferencia también se ve en la interfaz (`security-reviewer`, PR de BUG-163). Ya pasaba antes de BUG-163 y es un canal más débil que su `fromBlocked`. Para quien bloquea está bien que no cuente, porque los mensajes le salen plegados.

## Cómo reproducir
Grupo con A, B y C. A bloquea a B. Escribe A: el `unreadCount` de B no cambia y el de C sube en 1. Escribe C: el de B sube en 1.

## Arreglo propuesto
Decisión de Yago. Contar para la bloqueada como si no hubiera bloqueo, y solo en una dirección (no contar ni mandar push a quien bloquea a la autora), igual que `blockedByMe`. Si se cambia, no aplica a los privados, donde el bloqueo cierra el chat.

# BUG-163 — `fromBlocked` del WebSocket le revela a la bloqueada que la han bloqueado

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código y `LiveMessageFlagsIT`; `security-reviewer` en la PR de BUG-148, 2026-12-08)
- **Área:** backend/chat
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-08, `security-reviewer` revisando BUG-148 (PR #437)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/message/service/ChatMessageBroadcaster.java` (`onMessageSent`) y `message/dto/MessageDto.java` (`fromBlocked`).

## Qué pasa
Desde T55b, la copia en directo de un mensaje de grupo lleva `fromBlocked: true` para cualquier participante que tenga un bloqueo con la autora, sea cual sea la dirección. Sirve para que su app no muestre el banner. Pero si A bloquea a B, B también recibe `fromBlocked: true` en los mensajes de A. Mirando los frames STOMP de `/queue/messages` (DevTools), B sabe que A la ha bloqueado. Eso va contra D-022.2 (no revelar el bloqueo). En la interfaz no se ve: BUG-148 pliega solo con `blockedByMe`, que va únicamente a quien bloquea.

## Cómo reproducir
A y B están en un grupo y A bloquea a B. B se suscribe a `/user/queue/messages` y A escribe en el grupo: el frame que recibe B lleva `fromBlocked: true`, y los de las demás autoras no.

## Arreglo propuesto
A la parte bloqueada no le hace falta saber el motivo, solo que no salga el banner. Hay dos opciones:
- Unificar `fromBlocked` y `mutedForMe` en un único campo neutro (p. ej. `quiet: true`) para todos los motivos.
- Mandarle a la bloqueada solo una marca que no distinga el motivo.

Hay que ajustar `conversations.provider.jsx`, que hoy mira `fromBlocked` y `mutedForMe`, y `LiveMessageFlagsIT`.

## Resolución (2026-12-08)
Se elimina `fromBlocked` del todo, sin campo neutro que lo sustituya. Un `quiet` por mensaje no bastaba: el silencio vale para todo el chat, así que una marca solo en los mensajes de una autora seguiría señalando el bloqueo. La bloqueada recibe ahora la misma copia que si no hubiera bloqueo. Quien bloquea ya recibía `blockedByMe` (BUG-148), y la app quita el banner con esa marca. Con un bloqueo, los privados no dejan escribir y el resto de chats son `GROUP`, así que no queda ningún caso sin cubrir. El historial REST no llevaba `fromBlocked`. `LiveMessageFlagsIT` y `ChatHistoryIT` comprueban que el frame en directo y el historial de la bloqueada son idénticos a los de una tercera. Queda fuera el canal lateral del contador de no leídos y del push, registrado como BUG-165.

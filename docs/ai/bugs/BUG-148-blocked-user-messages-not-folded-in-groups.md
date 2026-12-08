# BUG-148 — En los grupos compartidos, los mensajes de una usuaria bloqueada no salen plegados

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** probable (lectura de código; `security-reviewer` en la PR de T55b, 2026-11-20)
- **Área:** frontend/messages
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-20, `security-reviewer` revisando T55b

## Dónde
`frontend/src/pages/messages/components/ChatPanel.jsx` (pinta todos los mensajes igual) y `frontend/src/features/messages/components/conversations.provider.jsx`.

## Qué pasa
D-022.6 dice que, en un grupo compartido, los mensajes de una usuaria que yo he bloqueado salen plegados como «Mensaje de una usuaria bloqueada · Ver», solo para quien bloquea y resuelto en el cliente. No hay ningún plegado: se ven completos, con nombre y avatar. El push, el contador de no leídos y el banner de T55b sí los dejan fuera.

## Cómo reproducir
Ana y Bea en el mismo grupo o chat de comunidad. Ana bloquea a Bea y Bea escribe en el grupo: Ana ve el mensaje completo.

## Arreglo propuesto
- **Mensajes en directo:** desde T55b, la copia que llega por WebSocket ya trae `fromBlocked: true` para quien tiene un bloqueo en cualquier dirección con la autora, y se puede usar tal cual.
- **Historial:** hace falta marcarlo igual en el servidor (`/api/conversations/{id}/messages`) o darle al cliente la lista de las usuarias que ha bloqueado.
- **Qué se pliega:** D-022.6 habla solo de «las que yo he bloqueado». Hay que decidir si también se pliega en la otra dirección; `fromBlocked` cubre las dos.
- **Tests:** test de `ChatPanel` con un mensaje plegado que se despliega con «Ver», e IT del historial marcado.

## Resolución (2026-12-08)
- Se pliega **solo para quien bloquea** (matiz de D-022.6). En las dos direcciones se revelaría el bloqueo a la bloqueada (`security-reviewer`, PR #437; D-022.2).
- Campo nuevo `blockedByMe`, solo en grupos y por lectora, en el historial (`GET /api/conversations/{id}/messages`, también con `after`) y en la copia en directo. El historial lo calcula con una sola consulta por página (`UserBlockRepository.findBlockedUsernamesAmong`). `fromBlocked` sigue igual, solo para el banner.
- El provider guarda `blockedByMe` de los mensajes en directo y `ChatPanel` pinta el plegado en los grupos; «Ver» despliega ese mensaje. No se pliegan los propios, los del sistema, los eliminados ni nada en los chats privados.

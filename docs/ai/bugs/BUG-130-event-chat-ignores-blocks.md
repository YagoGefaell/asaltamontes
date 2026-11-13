# BUG-130 — El chat de la quedada ignora los bloqueos con la organizadora

- **Estado:** resuelto (PR `fix/bug-130-event-chat-blocks`)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, tras decidir)
- **Detectado:** 2026-11-11, revisión de seguridad de la PR de BUG-119
- **Decisión:** [D-038 punto 3](../DECISIONS.md)

## Dónde
`message/service/EventChatService.java` `open` (~líneas 75-78) y `requireCanWrite` (~línea 167): usan `canView` (visibilidad y pertenencia) sin mirar `BlockService`.

## Qué pasa
BUG-119 hace que detalle, .ics, asistentes y join de una quedada respondan 404 si hay bloqueo en cualquier dirección con la organizadora (D-022). El chat de la quedada no aplica esa regla: quien ya estaba apuntada y luego fue bloqueada (o bloqueó) puede seguir abriendo el chat y escribiendo en él, compartiendo espacio con la organizadora.

## Cómo reproducir
1. A organiza una quedada pública; B se apunta (GOING, entra en el chat).
2. A bloquea a B.
3. B abre el chat de la quedada y escribe: sigue funcionando; A lo ve.

## Decisión (Yago, D-038 punto 3)
Si la organizadora y una apuntada se bloquean (en cualquier dirección), a la apuntada se le cancela la plaza (sube la siguiente de la lista de espera) y sale del chat de la quedada, coherente con BUG-119. Entre dos apuntadas que no son la organizadora, como en los grupos (D-022.6): siguen juntas y los mensajes de la bloqueada salen plegados para quien bloquea. La PR pasa por `security-reviewer`.

## Resolución (2026-11-13)
- `BlockService.block` publica `UserBlocked`; `EventService.onUserBlocked` (listener síncrono, en la misma transacción) cancela la plaza —GOING o lista de espera— de la apuntada en las quedadas no terminadas que organiza la otra persona, en cualquier dirección. Reutiliza `cancelAttendance` (sube la siguiente, contadores, sale del chat con motivo `LEFT`). En quedadas terminadas o canceladas (el chat sigue legible 7 días) la fila se conserva pero sale del chat. El motivo del chat es el neutro `LEFT`, para que la bloqueada no se entere por el WebSocket. `join` toma el mismo candado de pareja que el bloqueo, antes del de la quedada, para que no aparezca una plaza después de que el bloqueo buscara plazas. Quien es owner/moderadora de la comunidad de la quedada conserva su plaza (D-026). Desbloquear no devuelve nada.
- `EventChatService.open` y `requireCanWrite` responden 404 con bloqueo con la organizadora (salvo staff), por si la plaza sobrevive a una carrera con el bloqueo.
- Entre dos apuntadas no cambia nada (D-022.6, plegado en cliente).

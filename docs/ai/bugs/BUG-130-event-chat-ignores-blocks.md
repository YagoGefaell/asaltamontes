# BUG-130 — El chat de la quedada ignora los bloqueos con la organizadora

- **Estado:** decidido, pendiente de implementar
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

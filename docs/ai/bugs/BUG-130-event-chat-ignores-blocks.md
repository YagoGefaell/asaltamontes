# BUG-130 — El chat de la quedada ignora los bloqueos con la organizadora

- **Estado:** abierto (decisión de producto pendiente)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, tras decidir)
- **Detectado:** 2026-11-11, revisión de seguridad de la PR de BUG-119

## Dónde
`message/service/EventChatService.java` `open` (~líneas 75-78) y `requireCanWrite` (~línea 167): usan `canView` (visibilidad y pertenencia) sin mirar `BlockService`.

## Qué pasa
BUG-119 hace que detalle, .ics, asistentes y join de una quedada respondan 404 si hay bloqueo en cualquier dirección con la organizadora (D-022). El chat de la quedada no aplica esa regla: quien ya estaba apuntada y luego fue bloqueada (o bloqueó) puede seguir abriendo el chat y escribiendo en él, compartiendo espacio con la organizadora.

## Cómo reproducir
1. A organiza una quedada pública; B se apunta (GOING, entra en el chat).
2. A bloquea a B.
3. B abre el chat de la quedada y escribe: sigue funcionando; A lo ve.

## Decisión pendiente (Yago)
Qué debe pasar con el chat al haber un bloqueo: ocultarlo para la bloqueada, sacarla del chat, o ocultar solo sus mensajes a la organizadora. No se arregla en la PR de BUG-119.

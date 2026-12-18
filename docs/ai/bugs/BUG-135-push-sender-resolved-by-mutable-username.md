# BUG-135 — El push de chat identifica a la remitente por `username`, que puede cambiar antes del envío asíncrono

- **Estado:** resuelto (PR fix/push-135-137)
- **Severidad:** baja
- **Confianza:** probable (lectura de código; security-reviewer de T42b)
- **Área:** backend (push)
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, pequeña)
- **Detectado:** 2026-11-17, T42b

## Dónde
`PushDispatcher.dispatchChatMessage` resuelve a la remitente con `SELECT id FROM users WHERE username = ?` usando `MessageDto.senderUsername()`.

## Qué pasa
El despacho es asíncrono. Si la remitente cambia de nombre de usuario y otra persona toma el antiguo antes de que corra, se excluye a la persona equivocada (la recibe la autora, o no la recibe otra) o no se envía el push.

## Arreglo propuesto
Llevar el id interno de la remitente en `MessageSentEvent` (clase interna que no sale de la API) y usarlo en el dispatcher.

# T49 — Que los avisos push lleguen de verdad y globo en el icono de la app

- **Estado:** T49a hecho; T49b hecho (globo en el icono); diagnóstico y robustez en [T49c](T49c-push-diagnostics.md)
- **Fase:** Octava ronda (2026-11-18). **Va primero**: sin ella, T42 no sirve en el móvil
- **Depende de:** T42a–d (hechas)
- **Rama sugerida:** `fix/T49a-push-presence` (cierra BUG-143), `feat/T49b-app-badge`
- **Cierra bugs:** BUG-143
- **Tamaño:** M → 2 PRs
- **Decisión:** D-046

## Objetivo
Con la app cerrada o en segundo plano, el móvil recibe un aviso cada vez que la escriben, la siguen, le dan «me gusta» o pasa algo en sus quedadas, como en Instagram. Y el icono de la app en la pantalla de inicio muestra el globo de pendientes.

## T49a — El push sale cuando la usuaria no está mirando (backend + front) · cierra BUG-143
Todo el diagnóstico y el arreglo están en [BUG-143](../bugs/BUG-143-push-suppressed-by-stale-websocket.md). En resumen:
- Latidos STOMP en el servidor (10 s / 10 s) para que una PWA congelada por iOS salga del registro en menos de 30 s.
- Presencia por sesión: visible u oculta, y qué chat tiene abierto. El cliente la envía en `visibilitychange`, `pagehide` y al cambiar de chat. Con la app oculta más de unos segundos, cierra el socket y lo reabre al volver.
- Regla de D-046:
  - Notificaciones: no hay push solo si hay una sesión **visible**.
  - Mensajes de chat: no hay push solo si una sesión visible tiene **ese** chat abierto.
- **Antes de tocar código**, pide a Yago las comprobaciones de BUG-143 (dispositivo en la lista, permisos de iOS, log de «Web Push» y métricas). Si `push.failed` sube, el problema es otro: regístralo como bug aparte y avisa.

**Criterios de aceptación**
- [ ] iPhone con la app en segundo plano: un mensaje nuevo llega como aviso en menos de 1 minuto, también si la usuaria tiene la web abierta en el portátil.
- [ ] Con el chat abierto y visible no llega el aviso de ese chat. Sí llega el de otro chat.
- [ ] Con la app visible en cualquier pantalla no llega el push de una notificación; se ve en la campana.
- [ ] Tests de BUG-143 en verde, y fallan sin el arreglo.

## T49b — Globo en el icono de la app (Badging API) (front + payload)
- **Qué:** el icono de la PWA en la pantalla de inicio muestra cuántos pendientes hay: notificaciones sin ver más chats con mensajes sin leer. Es el número que ya suman la campana y los mensajes de la cabecera de Inicio.
- **Cómo:**
  - El payload del push (T42b, `PushContentFactory`) añade `badge`: el total de pendientes de la destinataria en ese momento. Se calcula en el envío con una consulta barata, la misma que usan los contadores de Inicio.
  - `push-sw.js` llama a `navigator.setAppBadge(badge)`, o a `clearAppBadge()` si es 0, dentro del `waitUntil` del evento `push`.
  - En la app, cada vez que cambian los contadores (`ConversationsContext.totalUnreadCount` + `useNotifications().unreadCount`), se llama a `navigator.setAppBadge` / `clearAppBadge`. Si `setAppBadge` no existe en el navegador, no hace nada.
- **Plataformas:** iOS 16.4 o posterior, con la PWA en la pantalla de inicio y el permiso de notificaciones concedido. Android Chrome, con la app instalada (en algunos lanzadores sale un punto en vez del número).
- **Privacidad:** el número no revela de quién es nada; va en el payload cifrado (RFC 8291) como el resto.
- **Criterios:**
  - [ ] Llega un mensaje con la app cerrada y el icono muestra 1. Llega otro aviso y muestra 2.
  - [ ] Al abrir la app y ver las notificaciones y el chat, el globo desaparece.
  - [ ] Navegadores sin Badging API: sin errores.
- **Tests:**
  - Vitest del hook del globo con `setAppBadge` simulado (con y sin soporte).
  - Test del payload con `badge`.
  - Test de `push-sw.js` (patrón de `pwa-sw.test.js`) en el que `push` con `badge: 3` llama a `setAppBadge(3)`.

### Límites conocidos de T49b (revisión de seguridad)
- El globo del icono **solo se actualiza cuando sale un push** o cuando la app está abierta. Si un mensaje no genera push (la usuaria tiene `chat_messages=false`, o el límite de uno cada 5 minutos de los chats de comunidad), el número queda desfasado hasta que abra la app.
- Dos pushes concurrentes pueden llegar desordenados al móvil, y el último en llegar fija el número (puede quedar uno menos o uno más hasta abrir la app).
- El número se calcula una vez por destinataria y envío, antes de enviar y fuera del presupuesto de tiempo de `SEND_BUDGET`; si no se puede contar, el push sale sin `badge` y el icono conserva su número.
- Pregunta abierta para Yago: con `show_preview=false` (T42d), ¿se oculta también el número del globo? Hoy no se oculta.

## Fuera de alcance
- Avisos agrupados por conversación en el centro de notificaciones del sistema (ya se usa `tag`).
- Sonidos propios.

## Riesgos
- Toca el WebSocket (STOMP) y lo que se envía en los avisos: `security-reviewer` en las dos PRs.
- La prueba real solo vale en un iPhone con la app instalada y por HTTPS (la Pi no tiene HTTPS público). **Yago la prueba en el VPS** tras desplegar. Deja en cada PR el checklist de la prueba.

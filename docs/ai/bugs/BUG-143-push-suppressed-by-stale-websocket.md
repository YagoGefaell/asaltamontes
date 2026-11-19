# BUG-143 — Los avisos push no llegan al móvil: el backend cree que la app sigue abierta

- **Estado:** resuelto (T49a, #351). Falta la prueba de Yago en el iPhone, que solo tiene sentido con BUG-144 (#362) desplegado: hasta entonces no llegaba ningún aviso
- **Severidad:** alta (los avisos push, prioridad de D-040, no llegan en el uso normal)
- **Confianza:** probable (deducido del código; falta confirmarlo con las comprobaciones de abajo)
- **Área:** backend (push, WebSocket) + frontend (PWA)
- **Tarea que lo resuelve:** [T49a](../tasks/T49-push-delivery-and-badge.md)
- **Detectado:** 2026-11-18, Yago probando la app instalada en iPhone: le escriben, le siguen, etc., y no le llega ningún aviso

## Dónde
- `push/service/PushDispatcher.java`: `hasOpenApp(userId)` descarta **todos** los dispositivos de una usuaria si tiene **cualquier** sesión STOMP registrada en `SimpUserRegistry`. Se aplica tanto a mensajes de chat (`dispatchChatMessage`) como a notificaciones (`dispatchNotifications`).
- `infrastructure/config/WebSocketConfig.java`: `enableSimpleBroker("/queue", "/topic")` **sin** `setHeartbeatValue` ni `TaskScheduler`. El broker no exige latidos, así que no detecta una conexión muerta.
- `frontend/nginx.conf`, `location /ws-asaltamontes`: `proxy_read_timeout 1h`.
- `frontend/src/features/messages/hooks/useWebSocket.js`: el cliente pide latidos de 4 s, pero el servidor no los negocia, así que no se usan.

## Qué pasa
1. **App en segundo plano en el iPhone.** iOS congela la PWA sin cerrar limpiamente el WebSocket. Sin latidos, el backend la sigue viendo conectada hasta que el TCP cae o pasa la hora de nginx. Durante ese tiempo no se manda ningún push a la usuaria.
2. **App abierta en otro dispositivo** (el portátil, otra pestaña): basta una sesión en cualquier sitio para que no llegue nada a ningún dispositivo. Una usuaria con la web abierta en el ordenador del trabajo no recibe nada en el móvil.
3. El resultado es justo el caso que más importa: el móvil en el bolsillo no recibe ningún aviso.

## Comprobaciones antes de arreglar (para descartar otras causas)
Yago, en el VPS y en el iPhone:
- [ ] En el iPhone, en **Ajustes → Notificaciones** de la app (T42d): ¿aparece el iPhone en la lista de dispositivos? Si no aparece, la suscripción nunca se registró. Revisa que la app esté añadida a la pantalla de inicio desde Safari, que iOS sea 16.4 o posterior y que se haya pulsado «Activar avisos».
- [ ] En iOS, **Ajustes → Notificaciones → Asaltamontes**: permitidas.
- [ ] En el VPS: `docker logs backend_app 2>&1 | grep -i "push"` (debe decir que Web Push está activado, no «Web Push is off»).
- [ ] Métricas `asaltamontes.push.sent` y `asaltamontes.push.failed` (`curl` al puerto de gestión dentro de la red del compose, README «Metrics»). Si `sent` no sube cuando te escriben con la app cerrada, se confirma este bug. Si `failed` sube, el problema está en la entrega (VAPID o el servicio de push de Apple) y es otro bug.

## Arreglo propuesto (T49a)
1. **Latidos STOMP en el servidor:** `setHeartbeatValue({10000, 10000})` con un `ThreadPoolTaskScheduler` en `enableSimpleBroker`. Una conexión que no da señales en unos 20–30 s se cierra y sale del registro. El cliente ya pide latidos; ajustar `heartbeatIncoming` y `heartbeatOutgoing` a 10 s para que coincidan.
2. **«App abierta» = visible, y solo en ese dispositivo para lo que se está viendo:**
   - El cliente informa de su visibilidad por STOMP (`/app/presence` con `{visible: true|false}` en `visibilitychange` y `pagehide`). Además, al pasar a oculta más de N segundos, cierra el WebSocket y lo reabre al volver: menos batería y menos sesiones fantasma.
   - El backend guarda por sesión si está visible. `hasOpenApp` pasa a «tiene alguna sesión **visible**».
   - Para **mensajes de chat**: solo se omite el push si una sesión visible de esa usuaria tiene **ese chat abierto** (el cliente informa del chat activo con la misma presencia). Con la app abierta en Inicio, sí llega el aviso del chat.
   - Para **notificaciones** (seguir, me gusta, quedadas…): se omite el push solo si hay una sesión visible; en ese caso ya lo ve en la campana.
   - Es la regla de D-046.
3. **Tests:**
   - IT: una sesión sin latidos se elimina del registro en menos de 30 s.
   - IT: con una sesión **oculta**, el push sale; con una sesión visible en otro chat, el push del chat sale; con una sesión visible en ese mismo chat, no sale.
   - Unitarios de `PushDispatcher` con las tres situaciones, que fallen hoy.
   - Vitest: `visibilitychange` envía la presencia y cierra o reabre el socket.
4. nginx: `proxy_read_timeout` puede quedarse en 1 h, porque con latidos cada 10 s nunca se alcanza. Añade un comentario explicándolo.

## Riesgos
- **Más tráfico.** Los latidos cada 10 s son unos bytes por usuaria conectada; despreciable con la carga de la demo.
- **Presencia por instancia:** una sola instancia del backend (D-007). T48 (varias réplicas) tendrá que llevar esto a un registro compartido; anótalo allí.
- **Toca el WebSocket y la autenticación de STOMP** (`WebSocketJwtInterceptor`) solo para leer la sesión: es aditivo, D-012. Pasa `security-reviewer`: la presencia no debe dejar ver a otras usuarias si alguien está conectada.

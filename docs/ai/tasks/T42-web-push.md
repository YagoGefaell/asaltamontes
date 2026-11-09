# T42 — Notificaciones push en la PWA (Web Push)

- **Estado:** pendiente
- **Fase:** Beta (después de la demo, **prioridad para abrir la beta**)
- **Depende de:** T07c (HTTPS en el VPS; sin contexto seguro no hay push), T18 (notificaciones), T26 (service worker e instalación)
- **Rama sugerida:** `feat/T42a-push-subscriptions`, `feat/T42b-push-sender`, `feat/T42c-push-service-worker`, `feat/T42d-push-settings`
- **Cierra bugs:** —
- **Tamaño:** L (cuatro PRs)
- **Origen:** Yago, 2026-11-09: no llegan avisos con la app en segundo plano. Decisión en `DECISIONS.md` D-035

## Objetivo
Que una usuaria con la PWA instalada reciba en el móvil un aviso del sistema cuando le escriben o pasa algo que le importa, aunque tenga la app cerrada. Sin push, la beta depende de que cada una se acuerde de abrir la app.

## Contexto
- Notificaciones en la app (T18): `notification/` crea filas en `NotificationService` y las entrega por STOMP en `NotificationListener` (`/user/queue/notifications`), **después del commit**. Preferencias por tipo en `notification_preferences` (sin fila = activado). Los bloqueos ya ocultan notificaciones (`BlockPair`).
- Los mensajes de chat **no son notificaciones**: llegan por STOMP en `ChatMessageBroadcaster` (`/user/queue/messages`). El push de mensajes se cuelga de ahí (o de su evento), no de `NotificationType`.
- Service worker (T26b): `frontend/pwa.config.js` usa `vite-plugin-pwa` con `strategies: 'generateSW'` y **sin caché de respuestas**. Para manejar `push` y `notificationclick` hay que pasar a `injectManifest` (SW propio con el precache de Workbox) o añadir un script con `importScripts`. Se mantienen los principios de T26b: nada de caché de API, y el kill switch (`VITE_PWA_KILL_SWITCH`) sigue funcionando.
- iOS: Web Push solo con la PWA **instalada desde Safari** (iOS 16.4 o posterior), y `Notification.requestPermission()` solo tras un gesto de la usuaria. En Safari sin instalar, la opción no aparece y se enseña a instalar (hoja de T26c).

## Alcance

### T42a — Suscripciones (backend + BD)
- Migración (`/new-migration`): tabla `push_subscriptions` con `id bigint`, `public_id uuid` (D-021), `user_id`, `channel` (`WEB_PUSH`; T43 añadirá `APNS`/`FCM`), `endpoint` (único), claves `p256dh`/`auth`, `user_agent` corto (para que la usuaria reconozca el dispositivo), `created_at`, `last_used_at`.
- `POST /api/push/subscriptions` (alta idempotente por `endpoint`; si el endpoint era de otra usuaria, se reasigna a la actual) y `DELETE /api/push/subscriptions/{publicId}` y por endpoint (al cerrar sesión).
- `GET /api/push/vapid-public-key`.
- Al cerrar sesión, el frontend borra la suscripción del dispositivo. Al borrar la cuenta (T24), se borran todas (añadir al `AccountPurgeService`).
- Límite de suscripciones por usuaria (p. ej. 10; la más antigua sale).
- Variables nuevas: `PUSH_VAPID_PUBLIC_KEY`, `PUSH_VAPID_PRIVATE_KEY`, `PUSH_VAPID_SUBJECT` (`mailto:` de contacto) → `.env.example`, `docker-compose.yml`, README y `PRODUCTION_SETUP.md` (Yago genera las claves del VPS). Sin claves, el push queda desactivado y la app funciona igual.

### T42b — Envío (backend)
- Interfaz `PushSender` (D-035) con implementación `WebPushSender` (librería Java de Web Push con VAPID; versión fija y revisada). T43 añadirá otras sin tocar la lógica de qué se envía.
- `PushDispatcher`, con envío **asíncrono y después del commit** (como `NotificationListener`): nunca bloquea ni tumba la transacción de origen.
- Qué se envía:
  - Cada notificación de T18 cuyo tipo esté activado en las preferencias de la destinataria.
  - Mensajes nuevos de chat (privado, grupo, comunidad, quedada) a las participantes, salvo la autora y las bloqueadas en cualquier dirección.
  - **No se envía push a quien tiene la app abierta**: si la usuaria tiene una sesión STOMP activa (`SimpUserRegistry`), no se envía (ya lo ve en la app). Se documenta la limitación de una sola instancia (D-007).
- Contenido mínimo, sin datos de más en la pantalla de bloqueo: título (nombre de la persona o del chat) y una vista previa corta. Que el texto se vea o no en la pantalla de bloqueo se puede configurar (T42d). El payload lleva solo `public_id`s y la URL de destino (D-021).
- Agrupación: un `tag` por conversación o destino para que el sistema sustituya el aviso anterior en vez de apilar 20. Los chats de comunidad muy activos se limitan (máximo un push por conversación y usuaria cada N minutos, p. ej. 5).
- Respuestas del servicio de push: `404`/`410` → se borra la suscripción; `429`/`5xx` → se registra y no se reintenta en bucle. TTL corto para los mensajes (que no lleguen avisos de hace dos días).
- Métricas/logs (T27): enviados, fallidos y suscripciones borradas, sin endpoints ni contenido en los logs.

### T42c — Service worker y alta en el frontend
- SW con manejadores `push` (siempre muestra la notificación: Safari revoca la suscripción si se reciben push sin aviso visible) y `notificationclick` (enfoca una ventana abierta y navega a la URL, o abre una nueva).
- Cliente: `features/push/` con la suscripción (`PushManager.subscribe` con la clave VAPID) y el registro en el backend. La suscripción se renueva al arrancar si cambió.
- **Pedir permiso solo tras un gesto y con contexto**: tarjeta en Inicio o en el chat tras el primer mensaje («Activa los avisos para enterarte cuando te escriban»), nunca nada más entrar. Si lo deniega, no se vuelve a insistir; en Ajustes se explica cómo reactivarlo desde el sistema.
- Contador en el icono (`navigator.setAppBadge`) con los no leídos, donde exista.
- Al abrir un chat, se cierran sus avisos pendientes (`registration.getNotifications({ tag })`).

### T42d — Ajustes de notificaciones
- En Ajustes: interruptor «Avisos en este dispositivo» (estado real del permiso y la suscripción), los tipos que ya existen en las preferencias de T18 más «Mensajes de chat», y la opción de mostrar o no la vista previa del mensaje.
- Lista de dispositivos con push activo (por `user_agent` y fecha), con opción de quitarlos.
- Respeta `DESIGN.md` y pasa `/ui-review`.

## Fuera de alcance
- Push nativo APNs/FCM y apps de tienda → T43.
- Silenciar una conversación concreta (se puede proponer como tarea aparte si las testers lo piden).
- Envío por email.

## Criterios de aceptación
- [ ] Android (Chrome, PWA instalada y sin instalar) y iPhone (iOS ≥ 16.4, PWA instalada desde Safari): con la app cerrada llega el aviso de un mensaje privado y de una notificación de T18, y al tocarlo se abre la pantalla correcta.
- [ ] Con la app abierta en primer plano no llega push duplicado.
- [ ] Un tipo desactivado en Ajustes no genera push; bloquear a alguien corta sus avisos en ambas direcciones.
- [ ] Cerrar sesión deja de enviar a ese dispositivo; borrar la cuenta elimina todas sus suscripciones.
- [ ] Suscripciones caducadas (`410`) se borran solas.
- [ ] Sin claves VAPID configuradas, la app arranca y funciona sin push.
- [ ] Ningún id interno ni dato de más en el payload.

## Tests requeridos
- Backend: alta/baja idempotente, reasignación de endpoint, límite por usuaria; dispatcher respeta preferencias, bloqueos, sesión activa y limitación de comunidad; borrado al recibir `410` (con `PushSender` simulado); purga al borrar la cuenta.
- Frontend (Vitest): flujo de permiso (concedido/denegado/no soportado/iOS sin instalar), registro y baja en logout, `notificationclick` navega a la URL.
- Comprobación manual en dispositivos reales sobre el VPS (HTTPS), con capturas en la PR.

## Notas y riesgos
- Toca datos personales (dispositivos, contenido de mensajes en avisos): **pasar `security-reviewer`** en T42a, T42b y T42c.
- La política de privacidad (T25c) debe mencionar los servicios de push de Apple, Google y Mozilla como destinatarios técnicos del aviso (con contenido mínimo). Revisarlo con Yago antes de la beta.
- En iOS la entrega es menos fiable que en Android (retrasos, avisos perdidos si el sistema ahorra batería). Es la razón de fondo de T43.
- Pasar de `generateSW` a `injectManifest` cambia cómo se genera el SW: hay que volver a comprobar el kill switch y los tests de `pwa-sw.test.js`.

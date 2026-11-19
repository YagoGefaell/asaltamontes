# T42 — Notificaciones push: dispositivos, envío genérico y Web Push en la PWA

- **Estado:** hecho (T42a, T42b, T42c y T42d)
- **Fase:** Siguiente bloque (2026-11-16): avisos en la PWA (D-040)
- **Depende de:** T18 (notificaciones). Solo para T42c: T07c (HTTPS, hecho) y T26 (service worker)
- **Rama sugerida:** `feat/T42a-push-devices`, `feat/T42b-push-dispatcher`, `feat/T42c-web-push-pwa`, `feat/T42d-push-settings`
- **Cierra bugs:** —
- **Tamaño:** L (cuatro PRs)
- **Origen:** Yago, 2026-11-09: no llegan avisos con la app en segundo plano. Decisiones en `DECISIONS.md` D-035, D-037 y **D-040** (2026-11-16: Web Push en la PWA, prioritario)
- **OK de Yago:** sí (2026-11-16), para T42a–d. Pasan por `security-reviewer` T42a, T42b y T42c.

## Objetivo
Que una usuaria reciba en el móvil un aviso del sistema cuando le escriben o pasa algo que le importa, aunque tenga la app cerrada. Sin push, la beta depende de que cada una se acuerde de abrir la app.

**Orden (D-040, sustituye al de D-037):** T42a → T42b → T42c → T42d. El backend (T42a–b) es genérico por canal. **El primer canal que se implementa es `WEB_PUSH`** (la PWA, sin tiendas); `EXPO` (la app de React Native, T43) se añade cuando exista la app, como otra implementación de `PushSender`, sin tocar el dispatcher. T42c **ya no es opcional**: es lo que hace llegar los avisos a las usuarias. En T42b se implementa solo `WebPushSender`; la decisión Expo/FCM se aplaza a T43.

## Contexto
- Notificaciones en la app (T18): `notification/` crea filas en `NotificationService` y las entrega por STOMP en `NotificationListener` (`/user/queue/notifications`), **después del commit**. Preferencias por tipo en `notification_preferences` (sin fila = activado). Los bloqueos ya ocultan notificaciones (`BlockPair`).
- Los mensajes de chat **no son notificaciones**: llegan por STOMP en `ChatMessageBroadcaster` (`/user/queue/messages`). El push de mensajes se cuelga de ahí (o de su evento), no de `NotificationType`.
- Service worker (T26b, solo afecta a T42c): `frontend/pwa.config.js` usa `vite-plugin-pwa` con `strategies: 'generateSW'` y **sin caché de respuestas**. Para manejar `push` y `notificationclick` hay que pasar a `injectManifest` o añadir un script con `importScripts`.

## Alcance

### T42a — Dispositivos (backend + BD)
- Migración (`/new-migration`): tabla `push_devices` con `id bigint`, `public_id uuid` (D-021), `user_id`, `channel` (enum: `EXPO` para la app; `WEB_PUSH` para la PWA), `token` (único por canal: token de Expo o endpoint de Web Push), claves `p256dh`/`auth` (nulas salvo en Web Push), `platform` (`IOS`/`ANDROID`/`WEB`), `label` corto (modelo o navegador, para que la usuaria reconozca el dispositivo), `created_at`, `last_used_at`.
- `POST /api/push/devices` (alta idempotente por canal + token; si el token era de otra usuaria, se reasigna a la actual), `DELETE /api/push/devices/{publicId}` y baja por token (al cerrar sesión), `GET /api/push/devices` (los de la usuaria).
- Al cerrar sesión, el cliente da de baja su dispositivo. Al borrar la cuenta (T24), se borran todos (añadir al `AccountPurgeService`).
- Límite de dispositivos por usuaria (p. ej. 10; el más antiguo sale).

### T42b — Envío (backend)
- Interfaz `PushSender` (D-035) con una implementación por canal:
  - `ExpoPushSender` (**no en T42b**: llega con T43, D-040): envía a la API de Expo Push. Es la opción más simple: un único servicio que entrega por APNs y FCM, y la app usa `expo-notifications` sin configurar nada más. **Alternativa a decidir con Yago al empezar:** enviar directamente a FCM (Android e iOS, con la clave APNs subida a Firebase) para no depender de los servidores de Expo. Al estar detrás de `PushSender`, cambiar más adelante solo toca esta clase.
  - `WebPushSender` (VAPID, Web Push estándar sin servicios de terceros; **la que se implementa en T42b**). Librería Java a elegir al empezar (p. ej. `nl.martijndwars:web-push`, o cifrado RFC 8291 propio sobre el `HttpClient` de Java si la librería arrastra dependencias viejas); justificarla en la PR.
- `PushDispatcher`, con envío **asíncrono y después del commit** (como `NotificationListener`): nunca bloquea ni tumba la transacción de origen.
- Qué se envía:
  - Cada notificación de T18 cuyo tipo esté activado en las preferencias de la destinataria.
  - Mensajes nuevos de chat (privado, grupo, comunidad, quedada) a las participantes, salvo la autora y las bloqueadas en cualquier dirección.
  - **No se envía push a quien tiene la app abierta**: si la usuaria tiene una sesión STOMP activa (`SimpUserRegistry`), no se envía (ya lo ve en la app). Se documenta la limitación de una sola instancia (D-007).
- Contenido mínimo, sin datos de más en la pantalla de bloqueo: título (nombre de la persona o del chat) y una vista previa corta, que se puede ocultar desde Ajustes (T42d). El payload lleva solo `public_id`s y la ruta de destino (D-021), que la app y la web traducen a su pantalla.
- Agrupación: un identificador por conversación o destino (`tag` en web, `threadId`/`collapseId` en nativo) para que el sistema sustituya el aviso anterior en vez de apilar 20. Los chats de comunidad muy activos se limitan (máximo un push por conversación y usuaria cada N minutos, p. ej. 5).
- Respuestas del servicio: token inválido o caducado (`DeviceNotRegistered` en Expo, `404`/`410` en Web Push) → se borra el dispositivo; `429`/`5xx` → se registra y no se reintenta en bucle. Caducidad corta en los mensajes (que no lleguen avisos de hace dos días).
- Variables nuevas (`.env.example`, `docker-compose.yml`, README, `PRODUCTION_SETUP.md`): claves VAPID (`WEB_PUSH_VAPID_PUBLIC_KEY`, `WEB_PUSH_VAPID_PRIVATE_KEY`, `WEB_PUSH_SUBJECT` = `mailto:` del contacto de la asociación) y cómo generarlas (comando documentado en el README). Las de Expo/FCM, con T43. Sin credenciales, el push queda desactivado y la app funciona igual.
- Métricas/logs (T27): enviados, fallidos y dispositivos borrados, sin tokens ni contenido en los logs.
- Heredado de T42a (criterios de aceptación de T42b): (1) el alta solo acepta endpoints `https` en el 443 de una lista blanca de servicios push (`PushDeviceService.PUSH_SERVICE_DOMAINS`: FCM, Mozilla, Apple, Windows), pero el DNS puede cambiar: `WebPushSender` debe resolver el host al enviar y rechazar direcciones privadas/loopback/link-local, sin seguir redirecciones y con timeout. (1b) Cerrar sesión en servidor no da de baja el dispositivo: si el cliente no llama a `/api/push/devices/unregister` (móvil compartido, sin red), el dispositivo sigue ligado a la usuaria anterior; valorar en T42b/T42c ligar el dispositivo a la sesión de refresco y borrarlo al revocarla. (2) Las cuentas con borrado solicitado (periodo de gracia) conservan sus dispositivos hasta la purga: el dispatcher no debe enviarles avisos.

- **Resultado de T42b (notas para T42c y T42d):**
  - `WebPushSender` va sobre el JDK (ECDH, HKDF, AES-GCM) y jjwt (ES256) sin librería nueva, y conecta por un socket TLS a la IP ya comprobada (`PinnedHttpsTransport`).
  - Payload cifrado (JSON): `{title, body, url, tag, kind, type}`. `kind` = `message` | `notification`; `url` es una ruta de la app. **El SW de T42c debe mostrar siempre `title`/`body`, usar `tag` como `tag` de la notificación y navegar a `url` en `notificationclick`.**
  - Los chats llevan `url = /messages?conversation=<uuid>`: **T42c debe hacer que `pages/messages/Messages.jsx` abra el chat desde ese parámetro** (hoy solo lo hace desde `location.state.selectedConversation`).
  - El SW debe validar que `url` es una ruta del propio origen (empieza por `/` y no por `//`) antes de navegar (security-reviewer de T42b).
  - Todavía no hay preferencia de «mensajes de chat» ni de ocultar la vista previa (T42d): el dispatcher envía siempre un extracto de 120 caracteres.
  - Cerrar sesión en el servidor no sabe qué dispositivo es: el cliente debe llamar a `POST /api/push/devices/unregister` antes de cerrar sesión (T42c). Sí se borran todos los dispositivos al «cerrar todas las sesiones» (`revoke-all`) y al suspender o bloquear una cuenta desde moderación.

### T42c — Web Push en la PWA (prioritaria, D-040) — hecho
Excepción expresa a «la PWA solo recibe arreglos» (D-037.3). Alcance:
- SW con manejadores `push` (siempre muestra la notificación: Safari revoca la suscripción si se reciben push sin aviso visible) y `notificationclick` (enfoca una ventana abierta y navega, o abre una nueva). Se mantienen los principios de T26b (nada de caché de API) y el kill switch.
- `features/push/`: suscripción con la clave VAPID, alta en `/api/push/devices` (`channel=WEB_PUSH`), renovación al arrancar.
- Pedir permiso solo tras un gesto y con contexto (Yago, 2026-11-17: **flotante abajo, encima de la barra inferior**, como el aviso de versión nueva; se dice «notificaciones», no «avisos»), nunca nada más entrar. En iPhone solo con la PWA instalada desde Safari (iOS 16.4 o posterior); si no está instalada, se enseña a instalarla (hoja de T26c).
- **Resultado de T42c (notas para T42d):**
  - Los manejadores viven en `frontend/public/push-sw.js` (cargado con `importScripts` desde el `sw.js` generado; sin `injectManifest`, así el test de T26b sigue vigilando la ausencia de caché). El SW valida `url` como ruta propia y, si no lo es (o es del servidor: `/api`, `/auth`…), abre `/home`.
  - Clave pública: `GET /api/push/web-config` → `{ enabled, publicKey }` (autenticado). Con `enabled=false` el cliente no ofrece nada.
  - `features/push/`: `webPush.js` (soporte, suscripción, alta, renovación, baja), `usePushPermission` (estados `loading | unsupported | ios-install | denied | ask | on`, reutilizable en Ajustes), `PushPermissionCard` (Inicio; «Ahora no» se recuerda en `asaltamontes.pushCardDismissed`, clave de dispositivo) y `PushBridge` (renovación al arrancar y navegación al tocar un aviso con la app abierta).
  - La renovación al arrancar solo actúa si ya hay suscripción: tras cerrar sesión no la hay (se borra en servidor y en el navegador), así que la siguiente usuaria del móvil no queda suscrita sin pedirlo; el permiso del navegador sí persiste y la tarjeta le ofrece «Activar avisos» sin volver a preguntar.
  - Si la sesión caduca (no se puede avisar al servidor) se borra la suscripción del navegador: el servicio push responderá 404/410 y el servidor borrará el dispositivo.
  - `Messages.jsx` abre el chat de `?conversation=<uuid>` (espera a la lista y suelta el parámetro a los 6 s si el chat no está en ella).
  - La política de privacidad promete poder ocultar la vista previa «en Ajustes» y desactivar los avisos: hasta T42d solo se puede desde el navegador.

### T42d — Ajustes de notificaciones — hecho
- **Backend:** «Mensajes de chat» como preferencia más (junto a los tipos de T18) y la preferencia de mostrar u ocultar la vista previa del mensaje.
- **Cliente:** en Ajustes, estado real del permiso en este dispositivo, los tipos de aviso, la vista previa y la lista de dispositivos con opción de quitarlos. Se hace **en la PWA** (D-040, con `/ui-review`) y más adelante se repite en la app (T43, fase de notificaciones).

- **Resultado de T42d:**
  - Migración `V42__push_preferences.sql` (tabla `push_preferences`: `chat_messages` y `show_preview`, sin fila = activados). Se separó de `notification_preferences` porque el chat no es un `NotificationType`: así la preferencia no puede tocar las notificaciones dentro de la app. Misma API: `GET/PATCH /api/notifications/preferences` añade `chatMessages` y `pushPreview` (el PATCH acepta cualquiera de los tres; sin ninguno, 400). Se incluyen en la descarga de datos y se borran al purgar la cuenta.
  - `PushDispatcher` quita a quien tiene `chatMessages=false` antes de la limitación de comunidad (no gasta su cupo) y construye el mensaje sin texto («Mensaje nuevo», con el nombre del grupo/persona en el título) para quien tiene `pushPreview=false`: el texto no llega al servicio push.
  - Ajustes → Notificaciones: estado real del permiso, activar/desactivar en este dispositivo, «Alguien me escribe en un chat», «Mostrar el principio del mensaje» y lista de dispositivos con «Quitar». El cliente guarda el `publicId` que devuelve el alta (`asaltamontes.pushDeviceId`, se borra al cerrar sesión) para marcar «Este dispositivo» y borrar también la suscripción del navegador al quitarlo.

## Fuera de alcance
- La app de React Native y su registro del dispositivo → T43 (usa la API de T42a).
- Silenciar una conversación concreta (tarea aparte si las testers lo piden).
- Envío por email.

## Criterios de aceptación
- [ ] Con un dispositivo registrado por canal y la app cerrada, llega el aviso de un mensaje privado y de una notificación de T18 (probado en la app de T43 o, si se hace T42c, en la PWA en Android y en iPhone instalada).
- [ ] Con la app abierta en primer plano no llega push duplicado.
- [ ] Un tipo desactivado en Ajustes no genera push; bloquear a alguien corta sus avisos en ambas direcciones.
- [ ] Cerrar sesión deja de enviar a ese dispositivo; borrar la cuenta elimina todos sus dispositivos.
- [ ] Los tokens caducados o inválidos se borran solos.
- [ ] Sin credenciales configuradas, la app arranca y funciona sin push.
- [ ] Ningún id interno ni dato de más en el payload.

## Tests requeridos
- Backend: alta/baja idempotente, reasignación de token, límite por usuaria; el dispatcher respeta preferencias, bloqueos, sesión activa y la limitación de comunidad; borrado al recibir token inválido (con `PushSender` simulado); purga al borrar la cuenta.
- Frontend (solo T42c, Vitest): flujo de permiso (concedido/denegado/no soportado/iOS sin instalar), alta y baja en logout, `notificationclick` navega a la ruta.

## Notas y riesgos
- Toca datos personales (dispositivos, contenido de mensajes en avisos): **pasar `security-reviewer`** en T42a, T42b y T42c.
- **Política de privacidad (va en T42c, la PR que activa los avisos para las usuarias; revisado con Yago 2026-11-16):** en `frontend/src/features/legal/legalDocuments.js`:
  - «Qué datos tratamos y para qué»: *«Notificaciones: si las activas, guardamos la suscripción de cada dispositivo (una dirección técnica que da el navegador y el tipo de dispositivo) para mandarte notificaciones de mensajes y actividad. Se borra al cerrar sesión, al desactivarlas o al borrar la cuenta.»*
  - Base legal: consentimiento (el permiso del navegador, que se retira desde Ajustes o desde el propio navegador).
  - «Con quién se comparte»: *«El servicio de notificaciones de tu navegador (Google para Chrome y Android, Apple para Safari e iPhone, Mozilla para Firefox): recibe la notificación (remitente y, si no lo ocultas en Ajustes, el principio del mensaje) para entregarlo en tu dispositivo.»*
  - Subir `TERMS_VERSION`/`UPDATED_AT` y `asaltamontes.legal.terms-version` en la misma PR. Yago aprueba los textos en la revisión. Si T46a se mergea antes, partir de su versión.
- Expo Push Service es un tercero más por el que pasa el contenido del aviso. Si eso pesa (privacidad o dependencia), se elige FCM directo en T42b.

## Seguimiento (Yago, 2026-11-18, D-044)
- La preferencia de **ocultar la vista previa** es global: también oculta el texto en las notificaciones de T18 (las push de esos tipos), no solo en las del chat. **Hecho (seguimiento D-044):** con la vista previa oculta, los avisos de T18 dicen quién (como el chat), pero no llevan títulos de quedada ni nombres de grupo o comunidad. Las notificaciones dentro de la app no cambian: ahí no hay pantalla de bloqueo.

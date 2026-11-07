# T40 — Notificaciones agrupadas (por fechas, solicitudes aparte y acciones repetidas)

- **Estado:** en curso — T40b y T40a hechas (PRs feat/T40b-follow-requests-screen y feat/T40a-notification-sections); T40c1 (backend) hecha en la PR feat/T40c-notification-aggregation; pendiente T40c2 (frontend)
- **Fase:** pulido de la demo
- **Depende de:** T18 (notificaciones), BUG-105 (o se resuelve dentro de T40b)
- **Rama sugerida:** `feat/T40a-notification-sections`, `feat/T40b-follow-requests-screen`, `feat/T40c-notification-aggregation` (T40c1), `feat/T40c2-notification-groups-ui`
- **Cierra bugs:** BUG-105 (si va en T40b)
- **Tamaño:** L (cuatro PRs: T40a, T40b, T40c1, T40c2)
- **Origen:** Yago, 2026-11-06, con la app en el móvil: «similar a Instagram, agrupar por "última semana", "último mes"…; las solicitudes para seguirte agrupadas en una fila que abre una pantalla como la de seguidoras/seguidas pero para aceptar; y que si 100 personas hacen lo mismo no queden 100 registros sino uno»

## Objetivo
Que Notificaciones se lea de un vistazo aunque haya mucha actividad: secciones por fecha, las solicitudes de seguimiento fuera de la lista y las acciones repetidas sobre lo mismo en una sola fila.

## Contexto
- `frontend/src/pages/notifications/Notifications.jsx`: lista plana, más nueva primero, paginada con `LoadMore` (T39). Cada `FOLLOW_REQUEST` lleva sus botones en la fila.
- `backend/.../notification/service/NotificationService.java`: una fila por destinataria y evento. Ya hay dedupe (índices parciales únicos), *cooldown* de `NEW_FOLLOWER`/`FOLLOW_REQUEST` y `EVENT_UPDATED` sustituye la no leída anterior. No hay notificación de «me gusta».
- **Retención (ya existe, T18):** `NotificationRetentionService` borra cada noche las leídas de más de 90 días y las no leídas de más de 180. No hace falta nada nuevo para la limpieza; T40c resuelve el volumen.
- `GET /api/users/me/follow-requests` (paginado), `POST …/{username}/approve|reject` y `approveAllPending` ya existen.

## Alcance

### T40a — Secciones por fecha (solo frontend)
- Cabeceras de sección como en Instagram: **Hoy · Ayer · Últimos 7 días · Últimos 30 días · Anteriores**. Se calculan en el cliente con la zona horaria del dispositivo (no `Europe/Madrid` fijo, ver BUG-063) y funcionan con el scroll infinito: una página nueva continúa la sección en curso sin repetir la cabecera.
- Secciones vacías no se pintan. Cabeceras con el estilo de título de sección de `DESIGN.md`.

### T40b — Fila de solicitudes y pantalla para aceptarlas
- Las `FOLLOW_REQUEST` **salen de la lista**. Arriba del todo, si hay alguna pendiente, una fila fija: avatar de la última, «Solicitudes de seguimiento» y «ana_trail y 4 más», con chevron y contador. Sin pendientes, no se pinta.
- Abre `/notifications/requests`: misma estructura que `FollowListPage` (seguidoras/seguidas), cada fila con avatar, nombre, @usuario y «Confirmar» / «Eliminar». El resultado se queda en la fila y se refleja en el contador al volver.
- Fuente de verdad: `GET /api/users/me/follow-requests` (estado real, no la notificación), así que no se repite BUG-105. Para la fila hace falta el total y la última solicitud: un `count` en la respuesta o un endpoint ligero.
- `FOLLOW_REQUEST_APPROVED` y `NEW_FOLLOWER` siguen en la lista normal.

### T40c — Agrupar acciones repetidas (dos PRs: T40c1 backend, T40c2 frontend)
- Una notificación por **(destinataria, tipo, objetivo)** mientras siga **sin leer**. Si llega otra igual, no se crea una fila: se actualiza la existente (sube `created_at`, guarda las 3 últimas actoras y el total). Una vez leída, la siguiente acción abre un grupo nuevo.
- Tipos agrupables: `EVENT_JOINED` (por quedada), `POST_COMMENT` (por publicación), `COMMUNITY_JOIN_REQUEST` (por comunidad), `NEW_FOLLOWER` (el objetivo es la propia destinataria: «ana_trail, marta y 98 más empezaron a seguirte»). El resto, uno a uno.

#### T40c1 — Backend (hecha)
- **BD (V34):** `actor_count int not null default 1`; las 3 últimas actoras (ids internos, newest first) en `payload.recentActorIds`, que **nunca sale** de la API. Índice parcial único `uk_notifications_group_unread (recipient_id, type, target_ref) WHERE read_at IS NULL AND type IN (…)`; sustituye a los cuatro índices por actora de V12/V13/V19. Migración sobre datos: pliega las no leídas existentes en la más nueva (con el total y las 3 últimas) y reescribe el `target_ref` de las `NEW_FOLLOWER` no leídas al `username` de la destinataria.
- **Servicio:** un `INSERT … SELECT unnest(…) ON CONFLICT (recipient_id, type, target_ref) WHERE … DO UPDATE` por lote de 500 (sin consultas por destinataria, destinatarias en orden ascendente para no cruzar bloqueos de fila). Sube `created_at`, incrementa `actor_count`, rota las actoras y mantiene el `public_id`. Si la actora ya está entre las 3 últimas no cambia nada (ni cuenta ni ping). El *cooldown* de 24 h de `NEW_FOLLOWER` mira también `recentActorIds`.
- **Lectura:** el contador de no leídas cuenta grupos. Un grupo se oculta cuando todas sus últimas actoras están bloqueadas por la destinataria; si no, `actorCount` descuenta las bloqueadas conocidas y `recentActors` no las incluye. Límite conocido: sin tabla de actoras, solo se descuentan las bloqueadas entre las 3 últimas.
- **DTO / WebSocket:** `NotificationDto` añade `actorCount` y `recentActors` (`ActorDto`, por `username`; `actor` es la primera). Las actualizaciones de un grupo se envían por WebSocket con el mismo `id`.
- **Cambio visible para el frontend:** `NEW_FOLLOWER` lleva ahora `target = USER / username de la destinataria` (antes el de la seguidora): hasta T40c2 la fila abre el propio perfil.

#### T40c2 — Frontend (pendiente)
- Texto: «ana_trail y 99 personas más se han apuntado a *Subida al Pindo*» (con `actorCount`, `recentActors` y `payload`). Avatares apilados (2) en la fila.
- Al tocar: objetivo (quedada, publicación, comunidad); `NEW_FOLLOWER` con `actorCount` 1 → perfil de la actora, con más → la lista de seguidoras propia (`target.ref` es su `username`).
- `mergeNotifications` (WebSocket y páginas): si llega un `id` ya presente, **sustituye** la fila y la sube arriba en vez de ignorarla.
- Tests Vitest: texto con 1, 2 y N actoras, sustitución de un grupo por WebSocket, y `/ui-review /notifications` (390 y 360 px, claro y oscuro).

## Fuera de alcance
- Notificaciones de «me gusta» (no existen; si se añaden, entran agrupadas desde el principio).
- Push (fuera de la demo).

## Criterios de aceptación
- [ ] T40a: secciones correctas en los límites (medianoche, día 7, día 30) y con páginas que cruzan secciones.
- [ ] T40b: ninguna `FOLLOW_REQUEST` en la lista; la fila muestra el total real y desaparece al resolver todas; en `/notifications/requests` aceptar o eliminar persiste al salir y volver.
- [x] T40c1 (backend) / [ ] T40c2 (frontend): 100 apuntadas a una quedada sin leer dejan **1** fila con total 100; tras leerla, la siguiente abre una fila nueva; el contador de no leídas cuenta grupos, no acciones.
- [ ] `/ui-review /notifications /notifications/requests` (390 y 360 px, claro y oscuro).

## Tests requeridos
- Frontend (T40a, T40b, T40c2): agrupación por fechas con fechas fijas; fila de solicitudes (con y sin pendientes); pantalla de solicitudes; sustitución de un grupo que llega por WebSocket.
- Backend (T40c1, hecho): IT de agregación (misma quedada, otra quedada, después de leer, con una actora bloqueada) y de la migración con datos existentes.

## Decisiones de Yago (2026-11-06)
1. **Ventana del grupo:** mientras siga sin leer; la siguiente acción tras leerla abre un grupo nuevo.
2. **Al tocar un grupo** se va al objetivo (quedada, publicación, comunidad o, para `NEW_FOLLOWER`, la lista de seguidoras). No se guarda la lista completa de actoras: basta `actor_count` y las 2 o 3 últimas en `payload`.
3. **Retención:** se queda como está (90 días las leídas, 180 las no leídas).

## Notas y riesgos
- T40c toca el `INSERT` en lote de `NotificationService`: es la parte con más riesgo (concurrencia con dos acciones a la vez sobre el mismo grupo; el `ON CONFLICT DO UPDATE` lo resuelve sin bloqueos largos).
- Orden sugerido: T40b (también arregla lo que más se nota) → T40a → T40c.

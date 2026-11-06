# T40 — Notificaciones agrupadas (por fechas, solicitudes aparte y acciones repetidas)

- **Estado:** pendiente (spec a validar con Yago: ver «Preguntas»)
- **Fase:** pulido de la demo
- **Depende de:** T18 (notificaciones), BUG-105 (o se resuelve dentro de T40b)
- **Rama sugerida:** `feat/T40a-notification-sections`, `feat/T40b-follow-requests-screen`, `feat/T40c-notification-aggregation`
- **Cierra bugs:** BUG-105 (si va en T40b)
- **Tamaño:** L (tres PRs)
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

### T40c — Agrupar acciones repetidas (backend + frontend)
- Una notificación por **(destinataria, tipo, objetivo)** mientras siga **sin leer**. Si llega otra igual, no se crea una fila: se actualiza la existente (sube `created_at`, guarda las 2 o 3 últimas actoras y el total). Una vez leída, la siguiente acción abre un grupo nuevo.
- Tipos agrupables: `EVENT_JOINED` (por quedada), `POST_COMMENT` (por publicación), `COMMUNITY_JOIN_REQUEST` (por comunidad), `NEW_FOLLOWER` (sin objetivo: «ana_trail, marta y 98 más empezaron a seguirte»). El resto, uno a uno.
- Texto: «ana_trail y 99 personas más se han apuntado a *Subida al Pindo*». Avatares apilados (2) en la fila.
- **BD:** migración Flyway (`/new-migration`) con `actor_count int not null default 1` y las últimas actoras en `payload` (o tabla aparte si se quieren listar todas: ver preguntas). Índice parcial único `(recipient_id, type, target_ref) WHERE read_at IS NULL AND type IN (…)` y `INSERT … ON CONFLICT … DO UPDATE` en el lote existente, sin consultas por destinataria (las quedadas grandes notifican a muchas a la vez).
- Bloqueos (T13) y cuentas borradas: una actora bloqueada no aparece en el grupo ni en el total que ve la destinataria.
- WebSocket: la actualización de un grupo se envía como la notificación con el mismo `id`; `mergeNotifications` la sustituye y la sube arriba en vez de ignorarla.

## Fuera de alcance
- Notificaciones de «me gusta» (no existen; si se añaden, entran agrupadas desde el principio).
- Push (fuera de la demo).

## Criterios de aceptación
- [ ] T40a: secciones correctas en los límites (medianoche, día 7, día 30) y con páginas que cruzan secciones.
- [ ] T40b: ninguna `FOLLOW_REQUEST` en la lista; la fila muestra el total real y desaparece al resolver todas; en `/notifications/requests` aceptar o eliminar persiste al salir y volver.
- [ ] T40c: 100 apuntadas a una quedada sin leer dejan **1** fila con total 100; tras leerla, la siguiente abre una fila nueva; el contador de no leídas cuenta grupos, no acciones.
- [ ] `/ui-review /notifications /notifications/requests` (390 y 360 px, claro y oscuro).

## Tests requeridos
- Frontend: agrupación por fechas con fechas fijas; fila de solicitudes (con y sin pendientes); pantalla de solicitudes; sustitución de un grupo que llega por WebSocket.
- Backend (T40c): IT de agregación (misma quedada, otra quedada, después de leer, con una actora bloqueada) y de la migración con datos existentes.

## Preguntas para Yago
1. **Ventana del grupo:** «mientras siga sin leer» (propuesta, como Instagram) o por periodo fijo (p. ej. un grupo por día).
2. **Ver quiénes:** ¿al tocar «ana_trail y 99 más» se abre la lista completa (necesita guardar todas las actoras) o basta con ir a la quedada/publicación, donde ya se ven asistentes y comentarios? Propuesta: ir al objetivo, sin tabla nueva.
3. **Retención:** ¿se mantienen 90 días las leídas y 180 las no leídas o se acortan (p. ej. 30/90) ahora que la sección «Anteriores» existe?

## Notas y riesgos
- T40c toca el `INSERT` en lote de `NotificationService`: es la parte con más riesgo (concurrencia con dos acciones a la vez sobre el mismo grupo; el `ON CONFLICT DO UPDATE` lo resuelve sin bloqueos largos).
- Orden sugerido: T40b (también arregla lo que más se nota) → T40a → T40c.

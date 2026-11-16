# T46 — Panel de administración: estado del servicio y usuarias

- **Estado:** pendiente
- **Fase:** Siguiente bloque (2026-11-16): administración (D-041)
- **Depende de:** T45a (la cuenta `STAFF` debe quedar fuera de las cifras y poder usar estas rutas). T46c depende además de T45b
- **Rama sugerida:** `feat/T46a-admin-stats`, `feat/T46b-admin-users`, `feat/T46c-admin-dashboard-front`
- **Cierra bugs:** —
- **Tamaño:** L (tres PRs)
- **Origen:** Yago, 2026-11-16: «métricas ligeras que no pongan en tensión al servicio»; saber cuántas usuarias hay conectadas y poder ver la información no comprometida de las usuarias, solo para administración.
- **Datos personales:** T46b y T46c pasan por **`security-reviewer`**.

## Objetivo
Que Yago (con la cuenta de T45 o cualquier `ADMIN`) vea de un vistazo cómo va el servicio y quién lo usa, **sin cargar la base de datos** y sin exponer datos sensibles.

Las métricas técnicas (latencia, errores, JVM) **no** van aquí: están en Prometheus (`:8081/actuator/prometheus`, T27a) y se verán en Grafana (T27e). Aquí van cifras de producto en español.

## Contexto (código a 2026-11-16)
- Panel: `frontend/src/pages/admin/AdminScreen.jsx` (pestañas Denuncias, Feedback, Verificaciones, Invitaciones), `Admin.css`, `AdminGuard`. Backend en `admin/controller/*` con `@PreAuthorize("hasRole('ADMIN')")` y `admin_audit_log`.
- `admin/controller/AdminUserController.java`: hoy solo `POST /api/admin/users/{username}/unsuspend`.
- Métricas: `infrastructure/metrics/BusinessMetrics.java` (gauge `asaltamontes.websocket.sessions.active`, contador `asaltamontes.messages.sent`; los contadores se reinician al reiniciar el backend, no sirven para «hoy»).
- **No existe** registro de última actividad de una usuaria (ni `last_seen` ni `last_login`). `RefreshSession` solo tiene `created_at`/`expires_at`/`revoked_at`.
- Usuarias conectadas: `SimpUserRegistry` de Spring da el número de usuarias **distintas** con sesión STOMP (`getUserCount()`), en memoria y gratis. Con varias réplicas (T48) haría falta el registro multi-servidor de Spring; se documenta.
- No hay caché de aplicación (sin Caffeine ni `@Cacheable`).

## Principios
1. **Ligero:** solo `COUNT` sobre columnas indexadas o tablas pequeñas; cada consulta nueva se mide con `EXPLAIN ANALYZE` sobre el seed y se pega en la PR. Si una necesita índice, migración (`/new-migration`).
2. **Caché de 5 minutos** de las cifras agregadas en memoria (un holder con marca de tiempo, o Caffeine si se justifica; sin Redis). Las «conectadas ahora» no se cachean (son gratis).
3. **Solo `ADMIN`** (incluida la cuenta `STAFF`); `MODERATOR` no.
4. Las cuentas `STAFF` **no cuentan** en ninguna cifra ni salen en la lista de usuarias.
5. Los datos de una usuaria concreta son personales: acceso registrado en `admin_audit_log`, mínimos y sin contenido (ni mensajes, ni publicaciones, ni ubicación).

## Alcance

### T46a — Estado del servicio (backend)
`GET /api/admin/stats` → un DTO (record) con:

| Bloque | Cifra | Cómo |
|---|---|---|
| Ahora | Usuarias conectadas | `SimpUserRegistry.getUserCount()` (sin caché) |
| Usuarias | Total (activas, sin borradas ni pendientes de borrado), nuevas en 7 días y en 30, suspendidas | `COUNT` sobre `users` |
| Actividad | Usuarias activas en 24 h, 7 días y 30 días | Columna nueva `users.last_active_on date` (ver abajo) |
| Chat | Mensajes enviados hoy y en 7 días | `COUNT` por `created_at` (medir; índice si hace falta) |
| Quedadas | Próximas, creadas en 7 días, plazas ocupadas en las próximas | `COUNT`/`SUM` sobre `events` y asistentes |
| Comunidades | Total y nuevas en 30 días | `COUNT` |
| Moderación | Denuncias pendientes, feedback sin ver, verificaciones pendientes | `COUNT` (ya existen las tablas) |
| Servicio | Versión desplegada (`BuildProperties`/`info`), arrancado desde (`RuntimeMXBean`), disco libre del volumen de media (`Files.getFileStore(...).getUsableSpace()/getTotalSpace()`, sin recorrer ficheros), push activados (cuando exista T42a: dispositivos `WEB_PUSH`) | sin BD |
| Meta | `generatedAt` (para que el front diga «hace 3 min») | |

**Última actividad (`last_active_on`)**: migración con `users.last_active_on date NULL` + índice. Se actualiza **como mucho una vez al día por usuaria**, al conectar por WebSocket (`SessionConnectedEvent`, donde ya escucha `BusinessMetrics`) con un `UPDATE users SET last_active_on = :hoy WHERE id = :id AND (last_active_on IS NULL OR last_active_on < :hoy)`, **asíncrono** (nunca retrasa la conexión). No toca el flujo de login (D-012). Es un dato personal mínimo: añadirlo a la exportación de cuenta (T24d) y anotar en la PR si la política de privacidad (T25c) lo cubre o hay que mencionarlo (preguntar a Yago, no cambiar textos legales sin su OK).

**Criterios:** [ ] responde en < 200 ms en frío con el seed y < 10 ms con caché; [ ] `MODERATOR` y `USER` → 403; [ ] `STAFF` no cuenta; [ ] `last_active_on` se escribe una sola vez al día aunque se reconecte 50 veces.
**Tests:** integración de cada cifra con datos controlados (incluida la exclusión de `STAFF`, borradas y suspendidas), permisos, caché (dos llamadas = una consulta), actualización diaria única de `last_active_on`.

### T46b — Usuarias (backend)
- `GET /api/admin/users?q=&status=&cursor=` paginado con cursor opaco (D-021), 20 por página, orden por alta descendente. `q` busca por prefijo de `username` o nombre visible (usar los índices de la búsqueda existente). `status`: `ACTIVE`, `SUSPENDED`, `PENDING_DELETION`.
  Cada fila: `username`, nombre visible, avatar, rol, estado, fecha de alta, `last_active_on`, nº de comunidades y de quedadas organizadas. **Sin email.**
- `GET /api/admin/users/{username}`: lo anterior más **email** y si está verificado, método de acceso (contraseña/Google, sin ids de Google), nº de seguidoras/seguidas, denuncias recibidas (número y enlace a la cola) e historial de suspensiones. **Cada consulta del detalle se registra en `admin_audit_log`** (`ADMIN_VIEW_USER`).
  - **Pendiente de confirmar por Yago:** mostrar el email solo en el detalle (recomendación, 2026-11-16). Si Yago dice que no, se quita del DTO; el resto no cambia.
- Nunca: contraseñas/hashes, tokens, IPs, fecha de nacimiento, ubicación, mensajes, contenido.
- Acciones: reutilizar las existentes (suspender/reactivar de T23c2/T23c4). No se añaden acciones nuevas en esta tarea.

**Criterios:** [ ] paginación por cursor sin `findAll()`; [ ] `STAFF` y borradas no salen; [ ] el detalle queda en el registro de auditoría; [ ] `MODERATOR` → 403; [ ] `docs/api-contract-v1.json` actualizado.
**Tests:** integración de filtros, búsqueda, cursor, exclusiones, permisos y auditoría; test de que el DTO de la lista no contiene `email`.

### T46c — Frontend
- Pestaña nueva **«Estado»** (primera del panel para `ADMIN`): tarjetas de cifras siguiendo `DESIGN.md` (stat tiles, sin gráficos en esta versión), «Actualizado hace N min» y botón de refrescar. Las «conectadas ahora» se refrescan cada 30 s solo mientras la pestaña está visible.
- Pestaña nueva **«Usuarias»**: buscador, filtro de estado, lista con scroll infinito (patrón de T39) y detalle en pantalla propia con acceso a «Suspender»/«Reactivar» existentes.
- Pensado para ordenador y móvil (D-037.5): `/ui-review /admin` a 390 y 360 px y a ancho de escritorio, claro y oscuro.
- Con TanStack Query (D-031): las cifras se reutilizan como mucho 1 min; la lista se refresca al entrar.

**Criterios:** [ ] la cuenta `STAFF` entra y ve Estado como pestaña inicial; [ ] un `MODERATOR` no ve ni Estado ni Usuarias; [ ] sin errores en consola.
**Tests:** Vitest de las dos pestañas (carga, vacío, error, permisos).

## Fuera de alcance
- Gráficas históricas y métricas técnicas → Grafana (T27e).
- Exportar listados, enviar correos a usuarias, editar perfiles ajenos.
- Cifras para marcas (D-028) → T34.

## Notas y riesgos
- Con miles de usuarias, `COUNT(*)` sobre `users` sigue siendo barato con la caché de 5 min; los recuentos de mensajes son los que hay que vigilar (índice por `created_at`).
- «Conectadas» cuenta usuarias con la app **abierta** (sesión STOMP), no instaladas. Explicarlo con un texto de ayuda en la tarjeta.

# T45 — Cuenta de administración oculta, creada en el despliegue

- **Estado:** pendiente (T45a y T45b hechos; T45c pendiente)
- **Fase:** Siguiente bloque (2026-11-16): administración (D-041)
- **Depende de:** — (T23 y T25, hechas: rol `ADMIN`, `admin_audit_log`, panel `pages/admin`)
- **Rama sugerida:** `feat/T45a-staff-account`, `feat/T45b-staff-panel-only-front`
- **Cierra bugs:** —
- **Tamaño:** M (dos PRs; T45c opcional y aparte)
- **Origen:** Yago, 2026-11-16. Decisión en `DECISIONS.md` D-041
- **OK de Yago:** sí al enfoque (2026-11-16). Toca la autenticación: **extender, no sustituir** (D-012), y **`security-reviewer` obligatorio** en T45a y T45b.

## Objetivo
Yago no tiene (ni quiere) cuenta de usuaria en la app, pero necesita entrar al panel de administración para ver cómo va el servicio. Se crea **una cuenta técnica de administración**:
- con usuario y contraseña propios, **sin la identidad de nadie** (ni nombre real, ni email real, ni Google);
- **creada por el despliegue** a partir de variables de entorno, nunca desde la web;
- **invisible para las usuarias** y que **solo sirve para el panel**.

Las administradoras «de verdad» del futuro siguen siendo cuentas normales con rol `ADMIN`; eso no cambia.

## Contexto (código a 2026-11-16, `main` e59925d)
- `user/domain/UserAccount.java`: `role` (`UserAccountRole`: `USER`/`MODERATOR`/`ADMIN`; autoridad `ROLE_<role>`), `email` **NOT NULL y único**, `is_verified`, `deletedAt`/`deletionRequestedAt`, suspensión.
- Login por **nombre de usuario** y contraseña: `auth/dto/LoginRequest` (`username`, `password`) → `AuthService`. Access token en el cuerpo, refresh en cookie httpOnly (`RefreshSession`, T06).
- Autorización: `infrastructure/config/SecurityConfig.java` (`authorizeHttpRequests`) más `@PreAuthorize("hasRole('ADMIN')")` en `admin/controller/*` y comprobaciones de rol en servicios (`AdminReportService`, `InviteService`, `CommunityVerificationService`).
- WebSocket: `WebSocketJwtInterceptor` autentica el `CONNECT` de STOMP.
- Hoy la cuenta de admin se crea registrándose como una usuaria y subiendo el rol a mano (`PRODUCTION_SETUP.md` §10, «crea tu cuenta de admin»; ese paso se sustituye por las variables de T45a). Esa cuenta sale en búsquedas, sugerencias y perfiles.
- Última migración en `main`: V37. Usar `/new-migration` (coge el siguiente número libre al implementar).
- Front: `pages/admin/AdminScreen.jsx` (pestañas), `AdminGuard`, `pages/settings/SettingsMenu.jsx` (entrada «Moderación»), barra inferior global.

## Diseño (acordado con Yago)

### Tipo de cuenta
- Columna nueva `users.account_type varchar(10) NOT NULL DEFAULT 'PERSON'` con `CHECK (account_type IN ('PERSON','STAFF'))`. Enum `UserAccountType` en `user/domain`. Las cuentas existentes quedan `PERSON`.
- Una cuenta `STAFF` tiene rol `ADMIN`, `is_verified = true` y email **marcador no entregable**: `<username>@staff.invalid` (dominio reservado `.invalid`, RFC 2606). Nunca se le envía correo.

### Creación en el despliegue (bootstrap)
- Variables nuevas: `STAFF_ADMIN_USERNAME` y `STAFF_ADMIN_PASSWORD` → `.env.example` (vacías, con comentario), `docker-compose.yml` (servicio backend), README y `PRODUCTION_SETUP.md` (paso nuevo para el VPS). **Nunca** valores reales en el repo.
- `StaffAccountBootstrap` (`ApplicationRunner`, en `admin/` o `auth/`; mirar dónde encaja mejor y justificarlo) al arrancar:
  1. **Variables vacías** → no hace nada (log `INFO`). Así la Pi y los tests siguen como hasta ahora.
  2. **Contraseña de menos de 16 caracteres** o usuario que no cumple `UserValidator` → **el arranque falla** con un mensaje claro (es un error de configuración; mejor no arrancar que dejar una cuenta débil).
  3. **No existe ese usuario** → crea la cuenta `STAFF` (hash con el mismo `PasswordEncoder` que el registro; nombre visible fijo, p. ej. «Administración»).
  4. **Existe y es `STAFF`** → si la contraseña de la variable no coincide con el hash, actualiza el hash y **revoca todas sus sesiones de refresh** (así se cambia la contraseña: se edita `.env` y se redespliega). Si coincide, no toca nada.
  5. **Existe y es `PERSON`** → **el arranque falla** («el usuario X ya es una cuenta de persona; elige otro nombre»). Nunca se convierte una cuenta de persona en `STAFF`.
  - Idempotente y seguro con varias réplicas futuras (T48): la creación tolera la violación de unicidad si otra instancia la crea a la vez.
  - La contraseña **nunca** aparece en logs ni en errores.
- Varias cuentas `STAFF` no hacen falta ahora: una por despliegue. Si cambia `STAFF_ADMIN_USERNAME`, la cuenta antigua **no se borra sola**: se documenta en `PRODUCTION_SETUP.md` cómo suspenderla.

### Solo sirve para el panel (backend, la garantía de verdad)
- Regla en `SecurityConfig` (extensión, no sustitución; p. ej. un `AuthorizationManager` o un filtro después de `JwtAuthFilter`) que, para una cuenta `STAFF`, **solo permite**:
  - `/auth/login`, `/auth/refresh`, `/auth/logout`;
  - `GET /api/users/me` (lo mínimo para que el front sepa quién es: `username`, `role`, `accountType`);
  - `/api/admin/**`;
  - lo que el panel necesite para pintar contenido denunciado: revisar `AdminReportDetail`; si carga imágenes por `/media/`, `media/controller/MediaAuthController` (`/internal/media-auth`) debe aceptar a `STAFF` igual que a `ADMIN`.
  
  Todo lo demás → **403** con el formato de error común (`common/exceptions`). Lista blanca, no lista negra: lo que se añada en el futuro queda cerrado por defecto.
- **WebSocket:** `WebSocketJwtInterceptor` rechaza el `CONNECT` de una cuenta `STAFF` (no cuenta como «conectada» en T46 ni recibe nada).
- Rutas de cuenta deshabilitadas para `STAFF` (quedan fuera de la lista blanca): registro con Google, restablecer contraseña, cambiar email, verificar email, borrar y exportar cuenta. `PasswordResetService` además ignora en silencio una petición para un email `@staff.invalid` (misma respuesta que para un email inexistente).

### Invisible para las usuarias
Como no puede seguir, escribir, apuntarse ni publicar, nunca entra en listas de seguidoras, chats, quedadas ni miembros. Queda cerrar las vías por las que se encuentra a alguien sin relación previa:
- perfil (`/api/users/{username}`) → **404**, igual que un usuario inexistente;
- búsqueda de usuarias, sugerencias/recomendaciones (`recommendation/`), autocompletado de menciones y cualquier listado global de usuarias → excluyen `account_type = 'STAFF'`;
- recuentos públicos de usuarias (si los hay) → la excluyen.
Hacer un `grep` de las consultas que listan `UserAccount` sin relación (búsqueda, recomendaciones, «a quién seguir», Explorar) y añadir el filtro; anotar en la PR la lista revisada.

### Las acciones de moderación no la delatan
- Revisar los textos visibles para usuarias que nombren a quien hizo una acción de moderación (notificaciones de contenido borrado, suspensión, verificación de comunidad, mensajes de sistema). Si alguno usa el `username` del actor, para una cuenta `STAFF` debe decir «la moderación» (o, mejor, no nombrar al actor nunca, para cualquier cuenta). Si se encuentra un caso con cuentas `PERSON` que ya filtra al moderador, **registrarlo como bug aparte** (no arreglarlo aquí).
- `admin_audit_log` sigue guardando el actor real.

## Sub-PRs

### T45a — Backend (migración + bootstrap + lista blanca + invisibilidad)
**Criterios de aceptación**
- [x] Con las dos variables definidas, el primer arranque crea la cuenta y el login con usuario/contraseña devuelve tokens; el segundo arranque no cambia nada.
- [x] Cambiar la contraseña en la variable y reiniciar actualiza el hash y cierra las sesiones abiertas.
- [x] Sin variables, arranca igual que hoy. Con contraseña corta o usuario de persona, no arranca y el mensaje lo explica.
- [x] Con un token de `STAFF`: `/api/admin/**` y `GET /api/users/me` responden; cualquier otra ruta `/api/**` (seguir, publicar, chat, quedadas, comunidades, ajustes, borrar cuenta) da 403; el `CONNECT` de STOMP se rechaza.
- [x] Su perfil da 404 y no aparece en búsqueda, sugerencias ni menciones.
- [x] `/api/users/me` incluye `accountType`. `docs/api-contract-v1.json` actualizado.
- [x] Contraseña ausente en logs. Variables en `.env.example`, `docker-compose.yml`, README y `PRODUCTION_SETUP.md`.

**Tests requeridos** (integración con Testcontainers): los cinco casos del bootstrap; la lista blanca (una muestra representativa de rutas prohibidas y todas las permitidas); WebSocket rechazado; 404 de perfil y exclusión en búsqueda y recomendaciones; que una cuenta `PERSON` con rol `ADMIN` sigue funcionando exactamente igual (sin cambios en los tests existentes).

**Hecho (T45a).** Notas de implementación:
- Migración `V38__users_account_type.sql`; `UserAccountType`; `UserSelfDto.accountType`.
- Bootstrap: `admin/staff/` (`StaffAccountBootstrap` → `StaffAccountService`, `StaffAdminProperties`). Va en `admin/` porque la cuenta solo existe para el panel; el login es el normal de `AuthService`. Contraseña de 16 a 72 bytes (límite de BCrypt).
- Lista blanca: `StaffAccessPolicy`, último `AuthorizationManager` de `SecurityConfig` (`anyRequest().access(...)`); cualquier cuenta no STAFF se comporta igual que con `authenticated()`. `/internal/media-auth` no necesita cambios: valida la firma de la URL sin mirar a la usuaria.
- WebSocket: `WebSocketJwtInterceptor` rechaza `CONNECT` (y SEND/SUBSCRIBE de una sesión ya abierta) de STAFF. `PasswordResetService` ignora `@staff.invalid`; el registro y el cambio de email rechazan ese dominio.
- Invisibilidad: filtro `account_type <> 'STAFF'` en `ActiveAccount.U` (búsqueda, seguidoras, miembros, asistentes, solicitudes), `ActiveAccountSql.isActive` (las tres recomendaciones), `findVisibleByUsernameIgnoreCase` (perfil, seguir, bloquear, informar, comunidades, quedadas, publicaciones: 404) y `findByLowerUsernameIn` (alta en grupos por nombre). No existe autocompletado de menciones en el backend.
- Consultas revisadas sin cambio: las del panel (`AdminReportQueries`, invitaciones, feedback, verificación) y las de unión por id de autoría, que solo muestran a quien ya escribió algo (STAFF no escribe).
- Acciones de moderación: ninguna notificación, mensaje de sistema ni email nombra al moderador (la cancelación de quedada por moderación usa a la organizadora como actor, el rechazo de verificación no dice quién decidió). Sin cambios; `admin_audit_log` guarda el actor real.

### T45b — Frontend: la cuenta `STAFF` solo ve el panel
- Tras el login, si `me.accountType === 'STAFF'`, la app redirige a `/admin` y **solo** monta el panel: sin barra inferior, sin cabecera de Inicio, sin conexión STOMP (no intentar conectar: el backend la rechazaría y se vería un error de reconexión), sin TanStack Query de feed/notificaciones. Menú mínimo con «Cerrar sesión».
- Cualquier otra ruta escrita a mano → redirige a `/admin`.
- El formulario de login es el mismo (usuario + contraseña); el botón de Google no aplica a esta cuenta (si intenta entrar con Google, el backend no tiene email real con el que casar).
- Pantallas en móvil y en ordenador (el panel se usará sobre todo en ordenador, D-037.5): `/ui-review` de `/admin` con la cuenta `STAFF`.

**Criterios:** [x] con la cuenta `STAFF` no se ve nada fuera del panel ni se lanzan peticiones que acaben en 403 (consola y red limpias); [x] con una cuenta `PERSON` admin todo sigue igual.
**Tests:** Vitest del enrutado por `accountType` y de que no se inicia STOMP.

**Hecho (T45b).** `AuthProvider` expone `isStaffAccount`, `accountResolved` y `appDataPaused` (true mientras no se conoce el tipo de cuenta o es STAFF): con él `useWebSocket`, `NotificationsProvider`, `ConversationsProvider` y `AuthGuard` no arrancan. `StaffRoutes` (`app/router.jsx`) solo monta el panel dentro de `StaffLayout` (cabecera «Administración», pestañas de secciones y menú ⋯ con «Cerrar sesión»); cualquier otra ruta va a `/admin`. Si `/me` falla se trata como persona (BUG-138). Sin barra inferior ni Ajustes. El botón de Google del login no se oculta: no se sabe quién entra antes de autenticarse. Tests: `app/staffAccess.test.jsx`.

### T45c — Segundo factor (TOTP) · opcional, pendiente de Yago
No se hace hasta que Yago lo pida. Si se hace: TOTP (RFC 6238) solo para cuentas `STAFF`/`ADMIN`, secreto cifrado en BD, alta con QR desde el panel, códigos de recuperación. Tarea aparte con su spec.

## Fuera de alcance
- El contenido nuevo del panel (estado del servicio, usuarias) → **T46**.
- Cambiar cómo se autentican las cuentas normales (D-012).
- Gestionar varias cuentas `STAFF` desde la web.

## Notas y riesgos
- Si la lista blanca se queda corta, el panel falla con 403 (visible en las pruebas manuales): mejor eso que dejar abierto algo.
- Las variables viven en el `.env` del servidor, como `POSTGRES_PASSWORD`: mismo nivel de protección (permisos 600, fuera del repo).
- Prueba manual: stack de desarrollo `docker compose -p asaltamontes-dev` con las variables puestas (WORKFLOW §10); nunca el compose de producción.

## Nota (Yago, 2026-11-18)
- Botón de Google para la cuenta STAFF: **no hace falta**, el backend ya lo rechaza.

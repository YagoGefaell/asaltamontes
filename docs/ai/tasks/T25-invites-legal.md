# T25 — Invitaciones para la demo y páginas legales

- **Estado:** hecha. T25a (#187), T25b (#191), T25c (#195; textos de la asociación en BUG-93, #201; textos legales cerrados por Yago, 2026-11-11) y T25d (#198) hechas. **T25e sustituida** por T07c3 (copia externa con restic, #318, D-029).
- **Fase:** 4 — Demo privada
- **Depende de:** T24 (hecha: correo, verificación, borrar/exportar cuenta), T23 (panel `pages/admin`, rol ADMIN/MODERATOR, `admin_audit_log`)
- **Rama sugerida:** una por sub-tarea (`feat/T25a-invite-codes`, …)
- **Cierra bugs:** —
- **Tamaño:** L → dividida en 5 sub-PRs
- **Spec:** refinada (2026-11-02) contra el código de `main`. **T25a toca autenticación (D-012): se extiende `AuthService`/`AuthController`, no se sustituyen; pasa por `security-reviewer`.** T25c toca datos personales (consentimiento): también `security-reviewer`.

## Objetivo
Controlar quién entra en la demo privada (50-100 usuarias) y tener lo mínimo legal para tratar datos personales en España/UE, sin bloquear la demo con burocracia.

## Contexto (código actual)
- Registro: `POST /api/auth/register` (`RegisterRequest`: fullName, username, email, password, confirmPassword) → `AuthService.register` → `UserService.registerUserWithProfile`. Google: `POST /api/auth/google` (`GoogleLoginRequest(code)`) → `AuthService.googleLogin` → `UserService.findOrCreateGoogleUser`, que **crea la cuenta si el email no existe** (aquí hay que meter la puerta).
- Admin: `backend/.../admin/` (`AdminReportController`, `AdminUserController`, `AdminVerificationController`, `admin_audit_log`) y `frontend/src/pages/admin` + `AdminGuard`. Última migración existente: V29 (usar la siguiente libre al implementar).
- Front de acceso: `pages/access/Register.jsx`, `Login.jsx`; Ajustes: `pages/settings/SettingsMenu.jsx`.
- Backups: servicio `backup` (T07b, dumps en volumen `postgres_backups`, 7 diarios + 4 semanales) y copia de `media_data` (T17c, últimas 3). Todo en la misma microSD. README, sección "Backups".
- Correo con Resend por SMTP, sin dominio verificado todavía (D-025); con `MAIL_HOST` vacío se escribe en el log.

## Sub-tareas

| Sub-tarea | Contenido | Depende de | Tamaño |
|---|---|---|---|
| **T25a** | Backend: códigos de invitación y modo de registro | T24 | M |
| **T25b** | Front: campo de código en registro/Google + gestión en el panel de administración | T25a | M |
| **T25c** | Páginas legales (borrador), aceptación versionada en el registro | T25a (mismo flujo de registro) | M |
| **T25d** | Enviar feedback (formulario + tabla + vista admin) | T23c3 | S |
| **T25e** | Copia externa de los backups y restauración probada | T07b, T17c | S (docs + script; ejecución por Yago) |

Orden recomendado: a → b → c; d y e son independientes y se pueden hacer en paralelo (e no toca código de la app).

---

### T25a — Backend: invitaciones y modo de registro
**Estado de la sub-tarea: hecho** (migración V30; rutas reales sin prefijo `/api` para auth: `GET /auth/registration-mode`; `/api/admin/invites`). Decisiones aplicadas: Q1 (`max_uses` configurable), Q2 (`INVITE_ONLY` por defecto; `OPEN` en el perfil `dev` y en tests), Q8 (solo ADMIN), Q9 (cuentas existentes sin código). Registro sin código/inválido: 400 `INVITE_INVALID` con el mismo mensaje para toda causa; Google sin código para email nuevo: 403 `INVITE_REQUIRED`. Límite por IP en `/auth/google` (10/min, `googlePerMinute`) además del de registro (3/min). Pendiente para T25b: el `code` de OAuth de Google ya se ha canjeado cuando se detecta que falta la invitación, así que el front debe pedirla antes del botón.
**Alcance**
- Migración Flyway nueva (`/new-migration`): tabla `invite_codes` (`id` bigint, `public_id` uuid v7 (D-021), `code_hash` único, `created_by` FK users, `max_uses` int ≥ 1, `used_count` int, `expires_at` timestamptz nullable, `revoked_at` nullable, `note` text opcional (p. ej. «grupo de Madrid»), `created_at`) y tabla `invite_redemptions` (`invite_id`, `user_id` único, `redeemed_at`) para saber quién entró con qué código.
- Configuración `asaltamontes.registration.mode = INVITE_ONLY | OPEN` (env `REGISTRATION_MODE`, por defecto `INVITE_ONLY` en la aplicación; el compose arranca en `OPEN` hasta desplegar T25b (el formulario aún no tiene campo de código) y hay que pasarlo a `INVITE_ONLY` entonces; `.env.example`, compose, README). `GET /api/auth/registration-mode` público, devuelve solo `{mode}` para que el front muestre o no el campo.
- Código: 10 caracteres de un alfabeto sin ambiguos (sin 0/O/1/I/l), generados con `SecureRandom` (≈ 50 bits), comparación insensible a mayúsculas y espacios. Mensaje de error **único y neutro** («Código no válido o caducado») para inexistente, caducado, agotado o revocado: no revela cuál.
- `RegisterRequest` gana `inviteCode` (obligatorio en `INVITE_ONLY`). El canje (`UPDATE … SET used_count = used_count + 1 WHERE used_count < max_uses AND revoked_at IS NULL AND (expires_at IS NULL OR expires_at > now())`) y la creación de la usuaria van **en la misma transacción**: si falla el registro no se consume el código; dos registros simultáneos con el último uso, solo uno gana.
- Google: `GoogleLoginRequest` gana `inviteCode` opcional. Si el email **ya existe** → login normal sin código. Si **no existe** y el modo es `INVITE_ONLY` sin código válido → 403 con código de error `INVITE_REQUIRED`. Nunca se crea la cuenta antes de validar el código.
- Admin (solo ADMIN; MODERATOR no): `POST /api/admin/invites` (`maxUses`, `expiresInDays` opcional, `note`; devuelve el código **una sola vez**), `GET /api/admin/invites` (paginado con cursor opaco; uso, caducidad, estado, quién lo ha usado), `POST /api/admin/invites/{publicId}/revoke`. Cada acción en `admin_audit_log`.
- Límite de intentos por IP en registro y Google (reutilizar el mecanismo de rate limiting de T06 si existe; si no, `UserActionLimiter`) para que no se pueda adivinar un código.

**Fuera de alcance:** UI (T25b); invitar por email (ver Q1).

**Criterios de aceptación**
- [ ] Con `INVITE_ONLY`, registrar sin código, con código inventado, caducado, agotado o revocado → mismo 4xx neutro y no se crea usuaria.
- [ ] Código válido: la usuaria se crea, `used_count` sube en 1 y queda la redención; con `max_uses = 1`, un segundo registro falla.
- [ ] Concurrencia: 2 registros simultáneos con el último uso → exactamente 1 éxito.
- [ ] Un registro fallido por validación (username repetido…) no consume el código.
- [ ] Google con email nuevo sin código → `INVITE_REQUIRED`, sin crear usuaria; con email existente → entra sin código; con código válido → crea y canjea.
- [ ] `OPEN` no exige código.
- [ ] Sin rol ADMIN → 403 en `/api/admin/invites`; el código en claro no vuelve a salir tras crearlo; cursores opacos (D-021); `docs/api-contract-v1.json` actualizado.

**Tests:** integración (Testcontainers) de todos los casos anteriores, incluido el de concurrencia; test de que la lista no expone el `Long id` ni el código en claro.

**Riesgos:** la puerta de Google toca `findOrCreateGoogleUser` (hay que separar «buscar» de «crear con código» con el cambio mínimo). Enumeración por fuerza bruta: mitigada por entropía + límite de intentos.

### T25b — Front: código de invitación y gestión
**Estado de la sub-tarea: hecho** (2026-11-02). `Register.jsx` pide el código arriba del formulario (visible en `INVITE_ONLY` o si llega `?invite=`, que se quita de la barra) y lo valida **antes de abrir Google** (`GoogleLoginButton` gana `onBeforeLogin`/`onError`); `INVITE_INVALID`/`INVITE_REQUIRED` se muestran con un único mensaje neutro. En `Login` y `Access` (Google sin código), `INVITE_*` explica que hace falta registrarse con código. Panel: pestaña «Invitaciones» en `/admin?tab=invites` (solo si el listado de invitaciones no da 403) y entrada «Invitaciones» en Ajustes → Moderación. **Pendiente manual de Yago:** el criterio de poner `REGISTRATION_MODE=INVITE_ONLY` por defecto en `docker-compose.yml` y `.env.example` NO se ha tocado en esta PR (se hará al desplegar).
**Alcance**
- `Register.jsx`: campo «Código de invitación» visible si `registration-mode` es `INVITE_ONLY`; admite `?invite=XXXX` en la URL (enlace de invitación que Yago manda por mensaje) que lo rellena y lo quita de la barra de direcciones. Registro con Google: ver riesgo del código OAuth abajo. Mensajes en español.
- Panel admin: pestaña «Invitaciones» en `pages/admin` (solo ADMIN): crear (usos, caducidad, nota), copiar código y enlace, lista con estado/usos, revocar. Seguir `DESIGN.md` y pasar `/ui-review`.

**Criterios:** [ ] se puede registrar con enlace de invitación en móvil (390 y 360 px, claro/oscuro); [ ] el código recién creado se muestra una vez con botón «Copiar enlace»; [ ] errores en español sin revelar el motivo exacto; [ ] la entrada de admin no aparece a una usuaria normal; [ ] **poner `REGISTRATION_MODE=INVITE_ONLY` por defecto en `docker-compose.yml` y `.env.example`** (T25a lo dejó en `OPEN` temporalmente); [ ] **pedir el código antes del botón de Google** (el `code` OAuth ya está canjeado cuando el backend detecta la falta de invitación).

**Tests:** Vitest de Register (con/sin modo, con `?invite=`, error neutro) y de la pestaña admin.

### T25c — Páginas legales y aceptación versionada
**Estado de la sub-tarea: hecho** (migración V31, 2026-11-02; pendiente de revisión de Yago). Decisiones aplicadas: Q3 (Yago como persona física; el correo de contacto queda como marcador `[correo de contacto pendiente de definir]` en `legalDocuments.js`), Q4 (16 años, en la casilla y los términos), Q5 (sin pantalla de re-aceptación), Q7 (los textos son borrador, con la marca visible). `GET /api/legal/versions` público; fallo de versión → 400 `TERMS_REQUIRED`. El aviso de cookies es en línea (no pop-up, DESIGN §4). Los tests de integración existentes siguen con `asaltamontes.legal.require-acceptance=false` (perfil test); en producción es `true`. Al borrar la cuenta (T24c) `terms_version` y `terms_accepted_at` se **conservan** en la tumba como prueba de consentimiento (no identifican a nadie). La versión se guarda también en la exportación de datos (T24d).
**Alcance**
- Páginas estáticas públicas (sin sesión; enlazadas en el pie de registro/login y en Ajustes): `/legal/terminos`, `/legal/privacidad`, `/legal/cookies`, `/legal/normas`. Contenido versionado en el front (`src/features/legal/`), con `VERSION` y fecha por documento. **Borrador mínimo en español con la marca visible «BORRADOR — pendiente de revisión legal»**; el texto lo valida Yago o la empresa, no Claude. Aviso informativo de cookies técnicas (sin consentimiento previo: solo cookie de refresh y almacenamiento técnico; **comprobar** que no hay analítica ni terceros; Photon/OSM y Google reciben la IP: citarlo en privacidad).
- Contenido mínimo de privacidad: responsable (Q3), finalidades, base jurídica, datos tratados (perfil, ubicación de quedadas, mensajes, imágenes), encargados (Resend, Google, OSM/Photon, Tailscale si aplica), plazos (14 días de gracia al borrar, retención de denuncias 30 días, backups hasta 4 semanas), derechos y cómo ejercerlos (acceso y supresión ya existen en Ajustes: T24c/d), contacto, edad mínima (Q4).
- Backend: migración con `users.terms_version` (text) y `users.terms_accepted_at` (timestamptz); versión vigente en configuración (`asaltamontes.legal.terms-version`). `RegisterRequest` y `GoogleLoginRequest` ganan `acceptedTermsVersion`; si no coincide con la vigente → 400. Casilla obligatoria sin premarcar en el registro, con enlaces; con Google, casilla antes del botón. Usuarias existentes: valor nulo; la re-aceptación al cambiar de versión queda fuera de la demo (Q5).
- `GET /api/legal/versions` público.

**Criterios:** [ ] no se puede registrar sin aceptar; [ ] queda versión y fecha en BD; [ ] las 4 páginas cargan sin sesión y llevan la marca de borrador; [ ] el aviso de cookies se cierra y recuerda la decisión (localStorage con try/catch); [ ] los textos citan cada servicio externo realmente usado (grep de dominios externos antes de cerrar).

**Tests:** integración (registro sin/con versión errónea/correcta; Google igual); Vitest de las páginas y la casilla.

**Riesgos:** el texto legal no es asesoramiento jurídico; quitar la marca de borrador solo con OK de Yago. Si se cambia el texto, subir `VERSION`.

### T25d — Enviar feedback
**Estado de la sub-tarea: hecho** (migración V32; `POST /api/feedback`, `GET /api/admin/feedback`, `POST /api/admin/feedback/{id}/seen`). Decisiones: límite 10/día por usuaria (`feedback-per-day`); `page_url` se reduce a la ruta en el servidor (sin query, fragmento ni host) y el front solo manda `location.pathname`; User-Agent truncado a 200; sin IP. **Borrado de cuenta:** el purge de T24c **elimina** su feedback (es texto libre suyo; la fila de `users` se queda como lápida, por lo que el `ON DELETE SET NULL` solo protege ante un borrado físico). **Exportación:** sección `feedback` (categoría, texto, ruta, user-agent, fecha; sin el estado interno). Panel: pestaña «Feedback» visible para ADMIN y MODERATOR (`/admin?tab=feedback`), filtro Nuevos/Vistos/Todos, «Marcar como visto». Entrada «Enviar feedback» en Ajustes → Aplicación (hoja inferior). La sección «Aplicación» ahora siempre aparece (antes solo si no estaba instalada la app).
**Alcance:** tabla `feedback` (`public_id`, `user_id` nullable con `ON DELETE SET NULL` para respetar el borrado de cuenta T24c, `category` BUG|IDEA|OTRO, `message` ≤ 2000, `page_url`, `user_agent` truncado, `created_at`, `status` NEW|SEEN). `POST /api/feedback` (autenticada, límite p. ej. 10/día por usuaria con `UserActionLimiter`); `GET /api/admin/feedback` paginado + marcar como visto (ADMIN/MODERATOR). Front: entrada «Enviar feedback» en `SettingsMenu`, hoja con categoría + texto, y lista en el panel admin. Texto plano siempre (nunca HTML). Incluir `feedback` en la exportación (T24d) y en el borrado (T24c).

**Criterios:** [ ] llega a la lista admin; [ ] límite diario con 429; [ ] export y borrado de cuenta lo cubren; [ ] no se guarda IP ni datos de más.

**Tests:** integración (crear, límite, permisos admin, borrado de cuenta); Vitest del formulario.

### T25e — Copia externa de los backups (coordinada con T07 y T28)
> **Sustituida por [T07c3](T07c-public-vps.md)** (D-029): la copia externa se hace en el VPS con restic a una Storage Box. Lo de abajo queda como histórico.
> **Sustituida por [T07c3](T07c-public-vps.md) (D-029, 2026-11-03):** con la demo en un VPS, la copia va cifrada con restic a un almacenamiento externo, no a un USB en la Pi. Lo de abajo queda como referencia.

**Principio:** esta sub-PR **no toca el servidor en vivo**: solo aporta scripts, documentación y checklist; Yago ejecuta los pasos en el host. Hasta que se cumpla, **no se invita a ninguna tester** (los datos dejan de ser desechables, D-014).

**Alcance**
- Opción recomendada: disco USB (SSD si es posible) conectado a la Pi, montado en el host (p. ej. `/mnt/backup-usb`, entrada en `fstab` con `nofail` y UUID), y un **script de host** `scripts/backup/offsite-sync.sh` + timer de `systemd` (o cron) que, cada noche **después** de `BACKUP_TIME`, copia con `rsync` desde el volumen `postgres_backups` (con `docker run --rm -v <project>_postgres_backups:/b:ro …`, solo lectura, sin tocar el contenedor `backup`) a `/mnt/backup-usb/asaltamontes/`, con rotación propia (p. ej. 14 diarios + 8 semanales + 3 de media) y fichero de estado `ok|failed <fecha>`.
- Verificación tras copiar: `pg_restore --list` sobre el último dump de la copia y comparación de tamaños/checksums.
- Documentar en README («Backups → Copia externa») y `SERVER_SETUP.md`: montaje, permisos, ver el estado, restaurar **desde la copia externa** y la prueba de restauración en una BD temporal (misma receta que T07b, apuntando al USB).
- Alternativa B (nube): `rclone` con cifrado (crypt) a almacenamiento externo; implica datos personales fuera de casa (encargado del tratamiento y mención en la política de T25c). No recomendada para la demo.
- Cifrado: si el USB puede salir de casa, LUKS o `age` sobre los dumps; si se queda en casa, opcional (Q6).

**Coordinación**
- **T07:** reutiliza el servicio `backup` y sus rutas sin cambiarlos; el estado del offsite lo escribe el script de host, no el compose. Si Yago prefiere montar el USB como bind mount del servicio `backup`, es un cambio de `docker-compose.yml` en una PR aparte y con su OK.
- **T28:** su checklist ya exige «copia externa funcionando con restauración probada»; T25e es lo que la satisface. Añadir en T28 el paso «comprobar que la copia nocturna no coincide con la ventana de carga» (la Pi comparte E/S y RAM).

**Criterios:** [ ] script y timer en el repo, probados con `--dry-run` y con un directorio local que simule el USB; [ ] README con restauración desde la copia; [ ] **checklist para Yago** en la PR: montar, activar el timer, ver un ciclo completo, restaurar en BD temporal desde el USB y anotar la fecha en `.ai/STATUS.md`; [ ] el script falla ruidosamente (estado `failed`) si el USB no está montado y **nunca escribe en la microSD** por error (`mountpoint -q`).

**Tests:** script de prueba en `scripts/backup/test/` (patrón de `test-backup-retry.sh`): origen y destino simulados, rotación y fallo por destino no montado.

**Riesgos:** USB lleno o desenchufado (el estado lo refleja; T27 puede leerlo); permisos del volumen Docker desde el host; estrés de E/S en la Pi durante el rsync (usar `nice`/`ionice`).

---

## Preguntas abiertas para Yago (con recomendación)

| # | Pregunta | Recomendación |
|---|---|---|
| Q1 | ¿Un código sirve para varias personas o uno por tester? | Ambos: `max_uses` configurable. Para 50-100: ~10 códigos «de grupo» con 10 usos y caducidad de 30 días, más códigos de 1 uso para casos concretos. Sin invitación por email por ahora. |
| Q2 | ¿Modo por defecto? | `INVITE_ONLY` en el servidor y `OPEN` solo en desarrollo/tests. |
| Q3 | ¿Quién figura como responsable del tratamiento y qué correo de contacto legal? | Tú como persona física durante la demo (sin monetización todavía) con un correo de contacto dedicado; revisar con Quobis/asesoría antes de abrir al público. |
| Q4 | ¿Edad mínima? | 16 años, sin verificación de edad; aviso en los términos. |
| Q5 | ¿Pantalla de re-aceptación al cambiar la versión de los términos? | Dejarla para después de la demo; mientras, se guarda la versión y se avisa por otro canal. |
| Q6 | ¿Copia externa: USB local o nube? ¿Cifrado? | USB en la Pi, sin nube (no sale ningún dato de casa ni hace falta un encargado nuevo); LUKS solo si el disco se va a mover. Mínimo útil: 64 GB; el disco lo pones tú. |
| Q7 | ¿Quién valida los textos legales? | Claude deja el borrador; Yago o Quobis lo validan antes de la primera invitación. Si no llega a tiempo, se mantiene la marca de borrador y la demo se limita a gente de confianza. |
| Q8 | ¿Pueden los MODERATOR crear invitaciones? | No; solo ADMIN. |
| Q9 | ¿Las cuentas existentes (seed) entran sin código? | Sí; el modo solo controla las altas nuevas. |

## Riesgos transversales
- **Google y el código OAuth:** el `code` de OAuth es de un solo uso; si el backend lo canjea y luego rechaza por falta de invitación, el front no puede reutilizarlo. Propuesta: pedir el código de invitación **antes** de lanzar Google (campo previo al botón «Registrarme con Google») y validarlo antes de canjear el `code`; `INVITE_REQUIRED` queda como red de seguridad que reinicia el flujo. A cerrar al implementar T25a/b.
- **Dominio de correo no verificado en Resend (D-025):** los correos de verificación pueden no llegar a todas las testers; confirmarlo antes de invitar.
- **Acceso de las testers a la red (D-013):** pendiente de decidir en T07; T25 asume que ya está resuelto. Con Tailscale, cada tester necesita además su invitación a la tailnet: incluirlo en la guía de bienvenida.
- **Borrado de cuenta:** feedback e invitaciones deben ser coherentes con T24c (anonimizar, sin FKs que impidan borrar).

## Fuera de alcance
Verificación de edad, consentimiento granular de cookies (no hay cookies no técnicas), traducción de los textos legales, política de monetización/marcas, contratos de encargado con proveedores (se documentan, no se negocian), 2FA.

### Actualización 2026-11-09 (BUG-112, decisión de Yago, D-036)
Google ya no recibe `inviteCode` ni `acceptedTermsVersion` y `INVITE_REQUIRED` desaparece: `POST /auth/google` no crea cuentas. Con un email nuevo devuelve un registro pendiente (token firmado de 15 minutos) y la cuenta se crea en `POST /auth/google/complete`, con la invitación y los términos del formulario de registro. Lo descrito arriba sobre «pedir el código antes del botón» queda sustituido por esto.


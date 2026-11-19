# T24 — Verificación de email, reset de contraseña y borrar/exportar cuenta

- **Estado:** en curso — T24a (backend), T24a2 (front de la verificación) y T24b (backend) y T24b2 (front del reset y del cambio de email) hechos en sus PRs; T24c hecho (backend) y T24c2 (front del borrado) hecho; T24d hecho (backend) y T24d2 (front) hecho; T24f (cambiar contraseña desde Ajustes) hecho; T24e (reautenticación propia con Google) hecho (#325); T24g (crear contraseña en cuentas solo-Google) pendiente
- **Fase:** 4 — Seguridad y cuentas
- **Depende de:** T06
- **Rama sugerida:** `feat/T24-account-lifecycle`
- **Cierra bugs:** BUG-025, BUG-042
- **Tamaño:** L
- **Spec:** refinada (2026-10-29). Código actual: `auth/` (`AuthService`, `RefreshSession`, `SessionController`), sin dependencia de correo ni variables SMTP. **Toca autenticación (D-012): se extiende `AuthService`, no se sustituye; cada PR pasa por `security-reviewer`.**

## Objetivo
El ciclo de vida completo de una cuenta, con lo que exige el RGPD: verificar el email, recuperar la contraseña, borrar la cuenta y exportar los datos.

## Enfoque
- Envío de email por SMTP configurable (`spring-boot-starter-mail`). Para la demo, un proveedor con plan gratuito (Brevo, Resend o similar; decidir con Yago). Plantillas HTML sencillas en español.
- Tokens de un solo uso con hash y caducidad (tabla `account_tokens`, `purpose` `VERIFY_EMAIL|RESET_PASSWORD|CHANGE_EMAIL`).
- `isVerified` empieza a tener efecto: sin verificar se puede entrar, pero con funciones limitadas (no crear eventos, comunidades ni mensajes privados) y un banner "Verifica tu email". Las cuentas de Google se marcan como verificadas.
- Cambiar el email exige verificar el nuevo.
- Borrar la cuenta: confirmación con contraseña, borrado o anonimización en cascada (los mensajes en grupos pasan a "Usuaria eliminada"), revocación de sesiones y borrado de medias.
- Exportar datos: JSON con perfil, posts, mensajes propios y eventos (descarga asíncrona o directa si es pequeño).

## Refinado (2026-10-29)

### División
| PR | Contenido | Depende de |
|---|---|---|
| **T24a** (hecho, backend) | Infra de correo (`MailSender` tras una interfaz, SMTP configurable, perfil `dev` con log en vez de envío), tabla `account_tokens`, verificación de email (BUG-025) | — |
| **T24b** (hecho, backend) | Reset de contraseña (olvidé la contraseña) y cambio de email con verificación del nuevo (BUG-042) | T24a |
| **T24b2** | Front de T24b: páginas públicas `/forgot-password` (+ enlace en el login), `/reset-password?token=` y `/confirm-email-change?token=`; en Ajustes, «Cambiar email» (nuevo email + contraseña actual; aviso «te hemos enviado un enlace al nuevo email»). Errores: 400 enlace inválido, 403 contraseña incorrecta, 409 en uso/Google, 429 con `Retry-After`. Con `/ui-review` | T24b |
| **T24c** | Borrar cuenta (confirmación con contraseña; Google: reautenticación reciente) y resolución de BUG-065/068 | T23c (destino de datos) |
| **T24c2** | Front de T24c: Ajustes → Seguridad → «Eliminar cuenta» (`/settings/delete-account`, hoy ruta muerta/enlace de Ajustes: comprobar #121). Explica los 14 días («tu cuenta se desactiva y se oculta; si vuelves a iniciar sesión antes de la fecha, se recupera; después se borra para siempre») y qué se borra. Pide la contraseña; para cuentas solo-Google (el front aún no lo sabe: hace falta `hasPassword` en `/api/users/me`) lanza de nuevo el flujo de Google con `prompt=login` y envía `googleCode`. `POST /api/users/me/deletion` → 202 `{scheduledFor}`: cerrar sesión en el cliente (el backend ya limpió la cookie), pantalla de despedida con la fecha. Errores: 403 «No hemos podido confirmar que seas tú», 409 (única administradora), 429 con `Retry-After`. En el login, nada nuevo: iniciar sesión recupera la cuenta (el correo de «sigue activa» avisa). Con `/ui-review` | T24c |
| **T24d** (hecho, backend) | Exportar datos (JSON) | T22a |
| **T24g** (pendiente, [ficha](T24g-google-only-create-password.md), D-044) | Crear contraseña desde Ajustes en cuentas solo-Google, con reautenticación de T24e. |
| **T24f** (hecho) | Ajustes → Seguridad → «Cambiar contraseña» (`/settings/password`), pedida por Yago el 2026-11-07. Solo frontend: envía el enlace de «¿Olvidaste tu contraseña?» (`POST /auth/forgot-password`, T24b) al email de la cuenta; la contraseña nueva se elige en `/reset-password`, que ya cierra todas las sesiones. Cuentas solo-Google (`hasPassword=false`): texto que explica que no tienen contraseña, sin botón. Errores en línea: 429 con `Retry-After`, resto genérico. Con `/ui-review` | T24b2 |
| **T24d2** (hecho) | Front: Ajustes → Seguridad → «Descargar mis datos» (`GET /api/users/me/export` con el token, guardar el blob como archivo; errores 401/429 con `Retry-After`; texto que explique qué incluye). Con `/ui-review` | T24d |

| **T24a2** | Front de la verificación: pantalla «Verifica tu email» a la que redirige el 403, con «Reenviar» (cooldown; también en Ajustes, `POST /api/users/me/verification-email`), página pública `/verify-email?token=` (`POST /auth/verify-email`) y mensaje del error `403 code=EMAIL_NOT_VERIFIED`. Con `/ui-review` | T24a |

### Como quedó T24a (2026-10-30)
- `infrastructure/mail`: `MailSender` (interfaz), `SmtpMailSender` (asíncrono, activo con `MAIL_HOST`), `LoggingMailSender` (por defecto). Variables `MAIL_HOST/PORT/USER/PASSWORD/FROM`, `MAIL_STARTTLS`, `MAIL_SSL`, `APP_BASE_URL`, `VERIFICATION_ENFORCE`; README: alta de Resend.
- Migración `V21__account_tokens.sql` (numerada tras la `V20` de #157: **mergear #157 antes**). Un token vivo por (usuaria, propósito); se guarda solo el SHA-256; se borra al usarse o sustituirse (`DELETE ... RETURNING`, atómico).
- `POST /auth/verify-email` (público, límite por IP, 400 uniforme) y `POST /api/users/me/verification-email` (reenvío: 1/min y 5/h por usuaria, 409 si ya está verificada). El registro envía el enlace.
- `VerifiedGuard` (una sola comprobación) aplicado a crear comunidad, evento, publicación, grupo y DM **nuevo**; apagado por defecto (`asaltamontes.verification.enforce=false`). Error `403` con `code=EMAIL_NOT_VERIFIED`.
- Google: las cuentas nuevas nacen verificadas. `UserAccount.isEnabled()` ya no depende de `isVerified` (BUG-025).
- Deuda registrada: BUG-083 (pre-registro con el email ajeno).

### Como quedó T24b (2026-10-30)
- `POST /auth/forgot-password` (siempre 202; límites: 5/min por IP y 3/h por dirección tecleada, exista o no), `POST /auth/reset-password` (valida la contraseña antes de gastar el token; revoca todas las `RefreshSession`, marca el email como verificado, cancela un cambio de email pendiente y avisa por correo) y cuentas solo-Google reciben un aviso sin enlace.
- `POST /api/users/me/email-change` (contraseña actual; límite 5/h por usuaria contando los fallos) guarda el nuevo email como `payload` del token `CHANGE_EMAIL` (migración **V23**, columna nullable: mergear **después de #161**, que usa V22) y avisa al email anterior; `POST /auth/confirm-email-change` lo aplica, verifica y avisa de nuevo. Un reset o un cambio invalidan los enlaces pendientes del otro. `PATCH /api/users/me` ya no cambia el email (BUG-042).
- BUG-084: el log de correos sin SMTP ya no escribe el cuerpo salvo `MAIL_LOG_BODY=true`; tope de correos por dirección destino (3/h, 6/día).
- Los access tokens ya emitidos siguen valiendo hasta 15 min tras un reset (solo se revocan los refresh).

### Como quedó T24b2 (2026-10-30)
- Login: enlace «¿Olvidaste tu contraseña?» → `/forgot-password` (pública solo para no autenticadas): email → mensaje único «Si hay una cuenta con ese email…» (202 siempre), 429 con `Retry-After` en línea.
- `/reset-password?token=` (pública, con o sin sesión): validación local de longitud y coincidencia antes de gastar el token; 400 → pantalla «Enlace no válido» con «Pedir un enlace nuevo»; éxito → «Iniciar sesión» (todas las sesiones quedaron revocadas).
- Ajustes → Seguridad → «Cambiar email» (`/settings/email`): email nuevo + contraseña actual; 403 marca el campo de contraseña, 409 mensaje genérico («No se puede usar ese email», cubre en uso, mismo email y cuenta solo-Google sin revelar más), 429 con minutos. Éxito: texto «Te hemos enviado un enlace a …» (sin pop-up).
- `/confirm-email-change?token=` (pública): consume el token una vez (también bajo StrictMode); 400 → error en línea.
- Limitación: el front aún no sabe si la cuenta es solo-Google, así que esas usuarias ven el 409 genérico al pedir el cambio (hace falta un campo `hasPassword` en `/api/users/me`; no se ha añadido para no tocar el backend en esta PR). Tras confirmar el cambio, el email de Ajustes se actualiza en la siguiente carga de sesión.

### Como quedó T24a2 (2026-10-30)
- Sin aviso permanente (Yago, revisión de #160): cuando una acción devuelve `403 EMAIL_NOT_VERIFIED`, `EmailVerificationRedirect` (callback de `api-client`) lleva a `/verify-email/required` (autenticada) con la explicación y «Reenviar» (`VerifyEmailPanel`: cooldown de 60 s, 429 y errores en línea; un 409 la marca como verificada); «Volver» regresa a donde estaba. Las pantallas no se bloquean por adelantado porque el front no sabe si `VERIFICATION_ENFORCE` está activo.
- Ajustes → «Verificar email» (`/settings/verify-email`): estado verificado/no verificado y «Reenviar».
- `/verify-email?token=` (pública, `pages/access/VerifyEmail.jsx`): consume el token una sola vez (también bajo StrictMode); éxito → «Continuar»; 400/sin token → error en línea.
- `api-client` expone `error.code` (ProblemDetail); `PostCreate` muestra «Verifica tu email…» ante `EMAIL_NOT_VERIFIED` (antes decía «Solo la propietaria…»). El resto de pantallas ya muestran `error.message`.
- Deuda registrada: BUG-085 (`FormError` pinta en turquesa).

### Como quedó T24d (2026-10-30)
- `GET /api/users/me/export` (sin migración): descarga directa (no asíncrona ni por correo; el límite de filas acota el tiempo) de un JSON `asaltamontes-export-v1` con cuenta y perfil, preferencias de notificaciones, publicaciones, comentarios, likes, mensajes enviados por ella, quedadas organizadas y asistencias, comunidades, a quién sigue y a quién ha bloqueado (solo `username`) y denuncias presentadas (sin la copia del contenido denunciado ni notas de moderación). Solo identificadores públicos (D-021); nada de contenido ni correo ajeno.
- Se escribe en la respuesta por páginas de 500 (keyset) sin cargar todo en memoria ni retener conexión; cada lista se corta en `asaltamontes.export.max-rows-per-section` (50000) y las cortadas aparecen en `truncatedSections`. Límite: 2 por usuaria y día (cada intento cuenta; la spec decía una: el segundo cubre una descarga fallida).
- Deliberadamente **no** es `StreamingResponseBody`: corre en despacho asíncrono, que el filtro JWT sin estado no autentica (respuesta 403 ya comprometida); escribir en el `HttpServletResponse` evita tocar la autenticación (D-012).

### Como quedó T24c (2026-11-01)
- `POST /api/users/me/deletion` (migración **V26**: `users.deletion_requested_at`, `users.deleted_at`): confirma con la contraseña; las cuentas solo-Google envían `googleCode` (código recién obtenido con `prompt=login`, mismo email verificado, token emitido hace < 5 min y `auth_time` < 5 min si viene). Cualquier fallo es el mismo 403. Límite 5/h por usuaria contando los fallos; 409 si es la única ADMIN. Efecto inmediato: sesiones revocadas, tokens de cuenta invalidados, cookie de refresco limpiada, el access token deja de valer (`JwtAuthFilter`, `AuthService`, WebSocket comprueban `isDeactivated()` junto a `isSuspended()`), correo con la fecha y cómo cancelar, auditoría `ACCOUNT_DELETION_REQUESTED`.
- Oculta durante los 14 días (`asaltamontes.account-deletion.grace-period`): no sale en búsquedas, sugerencias, listas de seguidoras/seguidas, miembros de comunidad, participantes de grupo, asistentes ni previsualizaciones de eventos; su perfil, sus publicaciones/comentarios y sus quedadas dan 404; nadie puede seguirla, bloquearla, denunciarla ni escribirle (`findVisibleByUsernameIgnoreCase` en las búsquedas por username hechas por otras; el login y el personal siguen con `findByUsernameIgnoreCase`). Los mensajes que escribió en chats y las filas de moderación no se ocultan hasta la purga.
- Recuperación: iniciar sesión con su contraseña o con Google dentro del plazo (`AccountDeletionService.recoverIfPending`, llamado desde `AuthService.login/googleLogin`; D-012: el flujo de login no cambia, solo se añade esa llamada). Pasado el plazo y antes de que corra el job, el login se rechaza como una contraseña incorrecta. Auditoría `ACCOUNT_RECOVERED` y correo.
- Purga (`AccountPurgeJob`, cada hora a :20, `purge-batch-size` 20; cada cuenta en su transacción, un fallo se registra y se reintenta): **la fila de `users` no se borra, se anonimiza** (username `deleted-xxxx`, email `...@deleted.invalid`, sin contraseña, perfil «Usuaria eliminada» sin bio, ciudad, teléfono, fecha de nacimiento ni foto) para que mensajes, quedadas y comunidades ajenas conserven sus FK y su sentido (cierra BUG-065). Se borran: sesiones, tokens, follows y solicitudes, bloqueos, notificaciones (recibidas y causadas), preferencias, solicitudes de unión, silencios, membresías y sus registros de baneo, sus publicaciones, comentarios y likes (con los contadores de las ajenas) y sus imágenes (filas y archivos). Por los servicios que tienen las reglas: sale de sus grupos (la última admin se sustituye, un grupo vacío desaparece: BUG-068), sus comunidades pasan a una moderadora o a la miembro más antigua (si no queda nadie se borran con su chat), cancela las quedadas que organiza y no han terminado (avisa a las asistentes) y libera sus plazas en las demás (promoviendo la lista de espera). Se conservan: los mensajes que escribió (también los de los privados; el remitente es la cuenta anonimizada), su plaza en quedadas ya terminadas, las denuncias (presentadas o recibidas) y el log de auditoría. Los nombres de usuaria en mensajes de sistema («ana salió del grupo») y en la vista previa del chat se reescriben al nombre anónimo.
- Auditoría: `ACCOUNT_DELETION_REQUESTED`, `ACCOUNT_RECOVERED`, `ACCOUNT_PURGED` en `admin_audit_log` (la última sin actor).
- `UserService.deleteUser` (nunca se llamaba) se elimina; sus tests (BUG-064) usan la purga.
- Pendiente de decidir con Yago: ver la descripción de la PR (tombstone vs borrado físico, mensajes de privados, reportes presentados).

### Como quedó T24c2 (2026-11-01)
- Backend mínimo: `hasPassword` (false en cuentas solo-Google) en `UserSelfDto` (`GET/PATCH /api/users/me`), con test y `api-contract-v1.json`. Desbloquea también el aviso del 409 de «Cambiar email» para cuentas de Google (queda como mejora futura).
- Ajustes → Seguridad → «Eliminar cuenta» (texto rojo al final, como «Cerrar sesión») → `/settings/delete-account`: explica los 14 días y qué se borra; contraseña (o, si `hasPassword` es false, aviso de que se pedirá Google) y hoja de confirmación (`ConfirmSheet`). Google: `useGoogleLogin` `auth-code` con `prompt: 'login'` y se envía `googleCode`.
- 202: se navega a `/account-deleted` (pública, la fecha viaja en el `state` de la navegación) y después se cierra la sesión local. Errores en la propia hoja: 403 «No hemos podido confirmar que seas tú», 409 única administradora, 429 con minutos.
- Pendiente de verificar con Google real: que `prompt=login` llegue al flujo de código de GIS (el backend ya exige código reciente y `auth_time` < 5 min).

### Decisiones propuestas (Yago confirma)
- Proveedor de correo: **SMTP genérico** configurable por variables (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD`, `MAIL_FROM`); para la demo, Brevo o Resend en plan gratuito. Variables nuevas → `.env.example`, `docker-compose.yml`, README.
- Tokens: 32 bytes aleatorios, se guarda solo el SHA-256; un solo uso; caducidad 24 h (verificación) y 30 min (reset); un token vivo por (usuaria, propósito): pedir otro invalida el anterior. Enlace a `/verify-email?token=…` y `/reset-password?token=…` (el front los consume por POST; el token no se loguea, BUG-040).
- Respuestas uniformes anti-enumeración: «olvidé la contraseña» siempre responde 202; límite por IP y por email (429 + `Retry-After`).
- Sin verificar: se puede entrar y usar lectura, chat con quien ya te sigue y apuntarse a quedadas; **no** crear comunidades ni quedadas, ni abrir DMs nuevos, ni publicar (T22). Una única comprobación central (`VerifiedGuard`), no repartida por servicios.
- Cuentas de Google: `isVerified = true` al crearlas (ya comprobamos `email_verified`, BUG-024).
- Reset de contraseña revoca todas las `RefreshSession` (T06) y avisa por correo del cambio. Cuentas solo-Google no tienen contraseña: «olvidé» responde igual pero no envía enlace de reset (envía aviso de «entra con Google»).
- Borrado: anonimización en lugar de borrado físico donde hay contenido ajeno (mensajes de grupo → «Usuaria eliminada»); borrado físico de perfil, follows, bloqueos, notificaciones, medias y sesiones, tras 14 días de gracia (confirmado).
- Exportación: ZIP/JSON generado bajo demanda, límite de una por día, enlace enviado por correo si tarda (asíncrono); solo datos propios (no mensajes de otras).

### Frontend
- Banner «Verifica tu email» con «Reenviar» (con cooldown), páginas `/verify-email`, `/forgot-password`, `/reset-password`, ajustes: «Cambiar email», «Descargar mis datos», «Eliminar cuenta» (ya hay entrada en Ajustes: comprobar que no sea una ruta muerta, ver #121). Textos en español, patrón de formularios de `DESIGN.md`.

## Criterios de aceptación
- [ ] Un token usado, caducado o sustituido falla con error uniforme; la BD no guarda tokens en claro.
- [ ] El flujo de reset no permite enumerar emails y revoca las sesiones.
- [ ] Las acciones limitadas fallan con un error claro («Verifica tu email») y el front lo muestra.
- [ ] Tras borrar la cuenta no queda dato personal en tablas propias; el contenido ajeno conserva sentido.
- [ ] La exportación solo contiene datos de quien la pide.

## Tests requeridos
- Integración de los flujos completos con `MailSender` falso; caducidad y reutilización; rate limits; guardia de verificación en cada endpoint limitado; borrado con otras filas dependientes (BUG-065/068); exportación sin datos ajenos.

## Decisiones de Yago (2026-10-29, D-025)
- **Correo:** Resend (plan gratuito) vía SMTP genérico, variables `MAIL_*`. Resend exige un dominio verificado y aún no lo hay: si `MAIL_HOST` está vacío, los correos **se escriben en el log** en lugar de enviarse (implementación `LoggingMailSender`, activa por defecto). El README documenta cómo dar de alta Resend (dominio, claves API, registros DNS, valores de `MAIL_*`).
- **Borrar la cuenta (T24c):** 14 días de gracia. La cuenta queda **desactivada y oculta** (no aparece en búsquedas, perfiles ni listados; sesiones revocadas) y, si vuelve a iniciar sesión dentro del plazo, se recupera. Pasado el plazo, un job hace el borrado definitivo (anonimización/borrado según la sección anterior).
- **Cuentas sin verificar:** se aplican los límites propuestos arriba (no crear comunidades ni quedadas, ni abrir DMs nuevos, ni publicar). **Debe poder apagarse por configuración** (p. ej. `app.verification.enforce=false`, por defecto apagado mientras no haya correo real) para que en la demo nadie quede bloqueada sin poder verificarse.

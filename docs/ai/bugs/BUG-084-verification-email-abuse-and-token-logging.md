# BUG-084 — El registro puede usarse para enviar correo a terceros y el modo log expone tokens

- **Estado:** abierto (parcial: resueltos 1, 2, 3, el tope global y la carrera de `issue()`; quedan solo el captcha y `VerifiedGuard`, que esperan decisión de producto)
- **Severidad:** media
- **Confianza:** confirmado (revisión de seguridad de T24a)
- **Área:** backend/auth, infra
- **Tarea que lo resuelve:** T24b (antes de reutilizar `AccountTokenService` para `RESET_PASSWORD`)
- **Detectado:** 2026-10-30, security-reviewer sobre T24a

## Dónde
`infrastructure/mail/LoggingMailSender.java`, `auth/controller/AuthController.java` (register), `infrastructure/ratelimit/AuthRateLimitFilter.java`, config de nginx / `application-prod.properties`

## Qué pasa
1. Con `MAIL_HOST` vacío se registra el cuerpo del correo con el token en claro (D-025 lo acepta en el servidor privado, pero un `MAIL_HOST` vacío por error en prod vuelve a este modo en silencio). Con reset de contraseña sería toma de cuentas para quien lea los logs.
2. `POST /auth/register` envía un correo a cualquier dirección: solo lo frena 3 registros/min por IP. Con muchas IP se puede dañar la reputación del dominio de envío.
3. El límite por IP usa `getRemoteAddr` resuelto desde `X-Forwarded-For`; si nginx conserva la cabecera del cliente (`$proxy_add_x_forwarded_for`) se evita con una IP falsa.
4. Menores: `SmtpMailSender` registra el email del destinatario en los fallos; `VerifiedGuard` no cubre unirse a comunidades, comentar ni dar like (decisión de producto pendiente); dos `issue()` concurrentes pueden chocar con la restricción única y el reenvío falla en silencio.

## Cómo reproducir
Registrar cuentas con emails ajenos desde IPs distintas / enviando `X-Forwarded-For` aleatorio.

## Hecho en T24b
- El cuerpo (con tokens) solo se escribe en el log con `MAIL_LOG_BODY=true`; por defecto solo el asunto. `SmtpMailSender` ya no registra el destinatario.
- Tope por dirección destino (`UserActionLimiter.mayEmail`: 3/hora y 6/día, configurables) para verificación, reset y cambio de email, tanto si lo pide ella como otra persona.
- Pendiente (a fecha de T24b): punto 3, captcha, tope global diario, `VerifiedGuard` y la carrera de `issue()`.

## Hecho en esta PR (`fix/BUG-84-mail-abuse-rest`)
- **Punto 3 (IP real):** nginx ya sobrescribía `X-Forwarded-For` y Caddy+realip estaban en `main` (T07c1/BUG-041), pero faltaba el backend: `server.forward-headers-strategy=framework` usa `ForwardedHeaderFilter`, que **no** cambia `getRemoteAddr()`; el filtro de rate limit veía siempre la IP del contenedor nginx (un solo contador para toda la app). Ahora `native` (RemoteIpValve de Tomcat, que solo confía en proxies de redes privadas/loopback, que es lo único que puede llegar al backend, no publicado). Test `ClientIpBehindProxyTest` (Tomcat embebido con `application-prod.properties`; falla con `framework`).
- **Tope global diario** de correos de cuenta: `asaltamontes.rate-limit.emails-global-per-day` (env `EMAILS_GLOBAL_PER_DAY`, 500 por defecto), dentro de `UserActionLimiter.mayEmail`, así que los tres flujos callan igual que con el tope por dirección (misma respuesta, no se revela el tope). Los correos rechazados por el tope por dirección no gastan el global. Contador en memoria (se reinicia con el backend). Test `GlobalEmailCapTest`.
- **Carrera de `issue()`:** `AccountTokenService.issue` toma un `pg_advisory_xact_lock` por usuaria y tipo antes de borrar+insertar; dos reenvíos concurrentes se encolan en vez de chocar con `uk_account_tokens_user_purpose`. Test `AccountTokenServiceIT` (sin el lock falla con la violación de unicidad).

## Queda
- **Captcha** en registro/reenvío: decisión de producto pendiente (no implementado).
- **`VerifiedGuard`** no cubre unirse a comunidades, comentar ni dar like: decisión de producto pendiente (no implementado).

## Arreglo propuesto
Registrar el cuerpo solo con opt-in (`MAIL_LOG_BODY=true`) o enmascarar el token fuera de dev; tope diario global y por dirección destino de correos de verificación; nginx con `proxy_set_header X-Forwarded-For $remote_addr` e `internal-proxies` en Tomcat; captcha más adelante.

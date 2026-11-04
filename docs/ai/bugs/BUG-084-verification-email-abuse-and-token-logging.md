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
- **Punto 3 (IP real):** nginx ya sobrescribía `X-Forwarded-For` y Caddy+realip estaban en `main` (T07c1/BUG-041), pero faltaba el backend: `server.forward-headers-strategy=framework` usa `ForwardedHeaderFilter`, que **no** cambia `getRemoteAddr()`; el filtro de rate limit veía siempre la IP del contenedor nginx (un solo contador para toda la app). Ahora `native` (RemoteIpValve de Tomcat, que solo confía en proxies de redes privadas/loopback, que es lo único que puede llegar al backend, no publicado). `server.tomcat.remoteip.internal-proxies` es configurable con `TRUSTED_PROXIES` (por defecto los rangos privados actuales). Test `ClientIpBehindProxyTest` (Tomcat embebido con `application-prod.properties`; falla con `framework`; con un peer no confiable ignora `X-Forwarded-For`). La IP de la clave del limitador de auth también se trunca a /64 en IPv6.
- **Topes de correo** (`UserActionLimiter.mayEmail`, solo verificación y cambio de email; **el reset de contraseña no pasa por aquí**, así que agotar los topes no lo bloquea): global diario `EMAILS_GLOBAL_PER_DAY` (500) con `emails-global-reserved-for-users-per-day` (100) reservados a usuarias autenticadas (el registro anónimo solo gasta hasta 400), y por IP y día `EMAILS_PER_IP_PER_DAY` (20; /64 en IPv6, `ClientIp.key`). Superado el tope de IP o global: no se envía y la respuesta es la normal (en el cambio de email, sin el 409 propio; el 409 queda solo para el tope por dirección). Un WARN al día al agotarse el global. Tests `GlobalEmailCapTest`, `ClientIpTest`, `EmailChangeServiceTest`.
- **Carrera de `issue()`:** `AccountTokenService.issue` toma un `pg_advisory_xact_lock(int,int)` (namespace propio) por usuaria y tipo antes de borrar+insertar; dos reenvíos concurrentes se encolan en vez de chocar con `uk_account_tokens_user_purpose`. Test `AccountTokenServiceIT` (sin el lock falla con la violación de unicidad).

## Queda
- **Recomendación para Yago (infra, no tocada aquí):** fijar IP/subred del contenedor nginx en compose y poner ese valor en `TRUSTED_PROXIES`; quitar la publicación `127.0.0.1:8080` del backend en el VPS (cualquier proceso local sería hoy un proxy confiable).
- Envío SMTP dentro de la transacción de `EmailChangeService.request` (un fallo del proveedor revierte el token; revisar).
- Los contadores de límites están en memoria: un reinicio del backend los pone a cero (aceptado para una sola instancia, D-007).
- **Captcha** en registro/reenvío: decisión de producto pendiente (no implementado).
- **`VerifiedGuard`** no cubre unirse a comunidades, comentar ni dar like: decisión de producto pendiente (no implementado).

## Arreglo propuesto
Registrar el cuerpo solo con opt-in (`MAIL_LOG_BODY=true`) o enmascarar el token fuera de dev; tope diario global y por dirección destino de correos de verificación; nginx con `proxy_set_header X-Forwarded-For $remote_addr` e `internal-proxies` en Tomcat; captcha más adelante.

# T24e — Reautenticación propia con Google (max_age + nonce)

- **Estado:** implementada en la PR `feat/T24e-google-reauth` (pendiente de probar en el VPS con una cuenta Google real). Antes: OK de Yago (2026-11-06) y cliente OAuth de la asociación configurado en el VPS (2026-11-11). Toca la autenticación (D-012): `security-reviewer`. Se prueba en el VPS con una cuenta Google real
- **Fase:** 4 — Seguridad y cuentas
- **Depende de:** #214 (BUG-87 parcial: `auth_time` obligatorio y reciente) y de que se pruebe con el cliente OAuth nuevo de la asociación
- **Cierra bugs:** BUG-87 (resto)
- **Rama sugerida:** `feat/T24e-google-reauth`

## Cuándo se necesita
Solo si, al probar #214 con una cuenta Google real, `auth_time` **no llega** en el id_token (la librería de Google Identity Services en modo `auth-code` no reenvía `max_age` ni `prompt`). Si llega, esta tarea no hace falta. **Nunca** un fallback a `iat`.

## Problema
`useGoogleLogin({ flow: "auth-code" })` no permite `max_age`, y su `prompt=login` no tiene efecto. Sin ellos, Google puede reutilizar una sesión antigua y la «reautenticación» para borrar la cuenta no prueba que quien está delante sea la dueña.

## Propuesta (extiende el flujo, no lo sustituye)
1. `GET /auth/google/reauth/start` (autenticada): el backend genera un **nonce de un solo uso** (aleatorio, 32 bytes, guardado como hash con caducidad de 5 min y ligado a la usuaria) y devuelve la URL de autorización de Google construida en el servidor con `prompt=login`, `max_age=0`, `nonce`, `state` (anti-CSRF, ligado a la sesión) y el `redirect_uri` ya registrado.
2. El front abre esa URL (redirección o ventana) y recibe el `code` en la pantalla de retorno existente.
3. En el borrado, `AccountDeletionService` canjea el `code`, verifica firma, audiencia y emisor (ya existe), exige `nonce` igual al emitido (y lo consume), `auth_time` presente y dentro de la ventana de 5 min (ya existe en #214) y que el email coincida con el de la cuenta.
4. El login normal de Google **no cambia**.

## Seguridad y pruebas
- `security-reviewer` obligatorio. Tests: nonce reutilizado, caducado, de otra usuaria, ausente; `state` inválido; `auth_time` viejo; flujo feliz.
- Migración Flyway para el nonce (tabla pequeña con limpieza) o reutilizar `account_tokens` con un nuevo propósito (preferible: ya tiene hash, caducidad y un solo uso).

## Preguntas para Yago
1. ¿Se aprueba esta propuesta si `auth_time` no llega?
2. ¿Redirección completa o ventana emergente? (Recomendación: redirección; en iPhone instalada como PWA las ventanas emergentes dan problemas.)

## Implementación (2026-11-13)
- Nonce en `account_tokens` con el propósito nuevo `GOOGLE_REAUTH` (migración V37 del CHECK), 5 min, un solo uso, un nonce vivo por usuaria.
- `POST /api/users/me/deletion/google-reauth` (en vez de `GET /auth/google/reauth/start`: bajo `/api/` ya exige sesión y no se toca la configuración de `/auth/**`, D-012) devuelve `{url, state}`. `prompt=login`, `max_age=0`, `nonce`, `state` y `redirect_uri` salen del servidor.
- `GoogleReauthService.verify`: intercambio con el `redirect_uri` de reautenticación, firma/audiencia/emisor, email verificado e igual al de la cuenta, `auth_time` presente y ≤ 5 min (sin fallback a `iat`) y nonce propio consumido al final. Cualquier fallo: el mismo 403.
- Front: redirección completa a Google y pantalla de retorno `/settings/delete-account/google-return` (comprueba el `state` de la pestaña, saca el `code` de la barra de direcciones y lo envía). El login normal de Google no cambia.
- Variable nueva `GOOGLE_REAUTH_REDIRECT_URI` (README, `.env.example`, compose, `PRODUCTION_SETUP.md` §7) y URI de redirección autorizada en el cliente OAuth.

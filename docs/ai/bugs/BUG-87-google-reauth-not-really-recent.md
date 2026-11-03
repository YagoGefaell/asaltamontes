# BUG-87 — La reautenticación de Google al borrar la cuenta no exige que sea reciente

- **Estado:** parcial (PR fix/BUG-87-google-reauth-recent); pendiente el nonce y, ver abajo, `max_age`/`prompt`
- **Severidad:** media
- **Confianza:** probable
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

## Qué pasa
`AccountDeletionService.isRecent` mira `iat` (siempre reciente: el code se canjea al momento) y solo `auth_time` si viene; Google no lo envía sin `max_age`, y `prompt=login` lo pone el front, no se verifica. Con un script en la sesión se puede lanzar el flujo con `prompt=none`.

## Arreglo propuesto
Pedir `max_age=0`, exigir `auth_time` presente y reciente, y un nonce de un solo uso emitido por el backend (cambia el flujo de Google: proponer antes a Yago, D-012).

## Decisión de Yago (2026-11-04)
#214 se queda en borrador hasta probarla con una cuenta Google real con el cliente OAuth nuevo de la asociación. Si `auth_time` llega, se mergea tal cual. Si no llega, **nada de fallback a `iat`**: la propuesta de reautenticación propia (max_age + nonce) está en [`T24e`](../tasks/T24e-google-reauth-propia.md) y no se programa sin su OK.

## Avance (parcial)
- Hecho: `AccountDeletionService.isRecent` exige `auth_time` presente y de menos de 5 min (antes, sin `auth_time` caía en `iat`). El front pide `auth_time` con el parámetro `claims` de GIS (`DeleteAccount.jsx`).
- Hallazgo: el cliente de código de Google Identity Services (`useGoogleLogin` con `flow: "auth-code"`) **no soporta `max_age` y descarta `prompt`** en ese flujo (solo envía `consent` / `select_account consent`). Por tanto `max_age=0` y `prompt=login` no se pueden pedir con esa librería; el `prompt: "login"` que había no tenía efecto. Pedir `max_age=0` exige construir nosotras la URL de autorización de Google (popup/redirect propio): cambia el flujo, **requiere OK de Yago** (D-012).
- Pendiente (OK de Yago): URL de autorización propia con `max_age=0` + `prompt=login`, y nonce de un solo uso emitido por el backend.
- A verificar a mano con una cuenta Google real: que Google incluya `auth_time` con `claims`; si no lo hiciera, el borrado de cuentas solo-Google se rechazaría hasta tener la URL propia.

## BLOQUEO antes de mergear (decisión de Yago)
- `iat` y `auth_time` deben estar en `[now-300, now+60]` (se rechaza el futuro y lo no numérico).
- Yago debe probar a mano con una cuenta Google real **solo-Google** que `auth_time` llega en el ID token con `claims`. Si no llega, esas cuentas no podrían borrarse (derecho de supresión). En ese caso decide Yago: mantener temporalmente el fallback a `iat` (revertir la exigencia de `auth_time`) o implementar la URL propia con `max_age=0`. No se ha puesto fallback silencioso.

# BUG-87 — La reautenticación de Google al borrar la cuenta no exige que sea reciente

- **Estado:** arreglado en la PR `feat/T24e-google-reauth`; falta probarlo en el VPS con una cuenta Google real y cerrarlo al mergear
- **Severidad:** media
- **Confianza:** probable
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c
- **Decisión:** [D-038 punto 5](../DECISIONS.md)

## Qué pasa
`AccountDeletionService.isRecent` mira `iat` (siempre reciente: el code se canjea al momento) y solo `auth_time` si viene; Google no lo envía sin `max_age`, y `prompt=login` lo pone el front, no se verifica. Con un script en la sesión se puede lanzar el flujo con `prompt=none`.

## Arreglo propuesto
Pedir `max_age=0`, exigir `auth_time` presente y reciente, y un nonce de un solo uso emitido por el backend (cambia el flujo de Google: proponer antes a Yago, D-012).

## Decisión de Yago (2026-11-04)
#214 se queda en borrador hasta probarla con una cuenta Google real con el cliente OAuth nuevo de la asociación. Si `auth_time` llega, se mergea tal cual. Si no llega, **nada de fallback a `iat`**: la propuesta de reautenticación propia (max_age + nonce) está en [`T24e`](../tasks/T24e-google-reauth-propia.md) y no se programa sin su OK.

## Seguimiento (2026-11-06)
#214 (arreglo parcial con `auth_time`) la cerró Yago sin mergear. El bug **sigue abierto**: lo resuelve [`T24e`](../tasks/T24e-google-reauth-propia.md) (reautenticación propia de Google con `max_age=0` y nonce de un solo uso). T24e tiene el OK de Yago, pero **no se empieza hasta que él avise de que el cliente OAuth nuevo de la asociación está listo**.

## Seguimiento (2026-11-11)
Yago avisa de que el cliente OAuth de Google de la asociación está configurado en el VPS (su parte de T24e, lista). Con eso se cumple la condición de D-038 punto 5 y T24e se puede empezar. Queda:
1. **Implementar [T24e](../tasks/T24e-google-reauth-propia.md)** en su rama `feat/T24e-google-reauth`: `max_age=0`, `auth_time` obligatorio y reciente y nonce de un solo uso emitido por el backend. Se extiende el flujo de Google sin sustituirlo (D-012) y nunca hay fallback a `iat`. Pasa por `security-reviewer`.
2. **Probarlo en el VPS con una cuenta Google real** (la Pi no tiene el cliente nuevo): borrar una cuenta de prueba con una sesión de Google antigua debe pedir la contraseña de Google otra vez.
3. Cerrar este bug con esa PR.

Pendiente de que Yago confirme que se empieza ya (no está en el orden de trabajo del 2026-11-11).

# BUG-87 — La reautenticación de Google al borrar la cuenta no exige que sea reciente

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** probable
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

## Qué pasa
`AccountDeletionService.isRecent` mira `iat` (siempre reciente: el code se canjea al momento) y solo `auth_time` si viene; Google no lo envía sin `max_age`, y `prompt=login` lo pone el front, no se verifica. Con un script en la sesión se puede lanzar el flujo con `prompt=none`.

## Arreglo propuesto
Pedir `max_age=0`, exigir `auth_time` presente y reciente, y un nonce de un solo uso emitido por el backend (cambia el flujo de Google: proponer antes a Yago, D-012).

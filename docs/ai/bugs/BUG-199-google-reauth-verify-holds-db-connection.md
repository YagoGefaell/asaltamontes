# BUG-199 — `GoogleReauthService.verify` es `@Transactional` y llama a Google dentro: mantiene una conexión del pool durante el HTTP

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; mismo patrón que BUG-91)
- **Área:** backend/auth
- **Tarea que lo resuelve:** PR `fix/BUG-199-201-202-account-security`
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/auth/service/GoogleReauthService.java:80-103` (`@Transactional public void verify`, que llama a `googleAuthService.exchangeCodeForIdToken` y `googleTokenVerifier.verify`). Llamado desde `AccountDeletionService.request` (línea 76) y `PasswordCreationService.create` (línea 61).

## Qué pasa
Ambos llamadores están deliberadamente fuera de transacción («must not hold a database connection while it waits», BUG-91), pero `verify` abre la suya al entrar por el proxy, así que el canje del código con Google y la descarga de certificados ocurren con una conexión de Hikari ocupada. Con Google lento, unas pocas peticiones de «eliminar cuenta» o «crear contraseña» con Google (cada cuenta tiene su cupo, pero son cuentas distintas) pueden agotar el pool y bloquear toda la API. `start()` también es transaccional pero no hace HTTP.

## Cómo reproducir
Test con `GoogleAuthService` simulado que bloquee, y comprobar con `TransactionSynchronizationManager.isActualTransactionActive()` dentro del mock (esperado `false`, hoy `true`).

## Arreglo propuesto
Quitar `@Transactional` de `verify` y de lo que no lo necesite; abrir transacción solo en el `consume` del nonce (`AccountTokenService.consume` ya es `@Transactional`). Test como el de BUG-91.

## Resolución
`verify` deja de ser `@Transactional`; el nonce se consume en la transacción propia de `AccountTokenService.consume`. Test: `GoogleReauthIT.verify_callsGoogleOutsideAnyTransaction_andStillSpendsTheNonce`.

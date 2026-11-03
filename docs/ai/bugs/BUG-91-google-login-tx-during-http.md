# BUG-91 — `AuthService.googleLogin` mantiene una transacción abierta durante la llamada HTTP a Google

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; ya era así antes de T25a)
- **Área:** backend/auth
- **Detectado:** 2026-11-02 (security review de #187)

`googleLogin` está anotado `@Transactional` y dentro llama a `googleAuthService.exchangeCodeForIdToken` (HTTP a `oauth2.googleapis.com`) y a `googleTokenVerifier.verify` (puede descargar claves). Mientras Google tarda, la transacción mantiene una conexión del pool de Hikari (10 por defecto) ocupada. Con Google lento o caído, unas pocas peticiones de `/auth/google` pueden agotar el pool y bloquear toda la API (el límite por IP de `/auth/google` lo mitiga solo en parte).

Arreglo propuesto: hacer el intercambio y la verificación fuera de la transacción y abrirla solo para buscar/crear la cuenta y generar los tokens (p. ej. `TransactionTemplate` o dividir el método), manteniendo el canje de la invitación en la misma transacción que crea la cuenta (T25a). Test: con `GoogleAuthService` simulado y lento, comprobar que no hay transacción activa durante la llamada.

# BUG-083 — Pre-registro con el email de otra persona y enlace con Google

- **Estado:** resuelto (opción A, D-044): `EmailVerificationService.claimWithGoogle`, llamado desde `AuthService.googleLogin` tras `recoverIfPending`. Una cuenta con contraseña y sin verificar queda verificada y sin contraseña; se revocan sus sesiones, se borran sus dispositivos push y sus enlaces pendientes (cambio de email incluido). Las verificadas, las de solo Google, la STAFF y las suspendidas no cambian
- **Severidad:** media
- **Confianza:** probable (lectura de código, sin test)
- **Área:** backend/auth
- **Tarea que lo resuelve:** T24b (junto al reset de contraseña)
- **Detectado:** 2026-10-30, revisión de T24a por Claude
- **Decisión:** [D-038 punto 5](../DECISIONS.md)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/user/service/UserService.java` (`registerUserWithProfile`, `findOrCreateGoogleUser`), `AuthService.googleLogin`

## Qué pasa
`POST /auth/register` no comprueba que quien se registra sea dueña del email. Si alguien registra la cuenta `victima@x.com` con una contraseña que ella conoce y, más tarde, la dueña real entra con Google con ese email, `findOrCreateGoogleUser` localiza la cuenta por email y le da una sesión sobre **la cuenta que creó la atacante** (que sigue conociendo la contraseña y puede entrar a la vez). Existe desde antes de T24a: la verificación de email no lo cierra porque la cuenta existente no se toca al entrar con Google (T24a no la marca como verificada a propósito).

## Cómo reproducir
1. Registrar `x@test.com` con contraseña `A` (sin verificar).
2. Entrar con Google como `x@test.com`: la sesión es de la cuenta registrada en 1, y `A` sigue funcionando.

## Avance en T24b
«Olvidé mi contraseña» ya existe y, al usarse, marca la cuenta como verificada y revoca sesiones: la dueña real puede recuperar una cuenta pre-registrada con su email. **El arreglo de `findOrCreateGoogleUser` sigue sin hacer**, a la espera de la respuesta de Yago a la pregunta de abajo.

## Arreglo propuesto
En `findOrCreateGoogleUser`, si la cuenta encontrada tiene `isVerified = false` y es de contraseña: Google demuestra la propiedad del email, así que se marca verificada, se **borra su `passwordHash`** (la dueña elige una nueva con «olvidé mi contraseña», T24b) y se revocan todas sus `RefreshSession`. Requiere T24b para no dejar sin contraseña a quien se registró de buena fe. Pregunta para Yago: ¿OK a que entrar con Google sobre una cuenta sin verificar elimine su contraseña?

## Spec propuesta (pendiente de OK de Yago)
**Requiere OK: toca el flujo de login con Google** (`AuthService.googleLogin`, D-012). Se hace con un gancho aditivo, como `recoverIfPending`; no toca `JwtAuthFilter`.
- **Estado real del código:** `findOrCreateGoogleUser` ya no existe (D-036/BUG-112). El hueco sigue en `AuthService.googleLogin` (líneas ~86-95): `findByEmail` devuelve la cuenta y `generateTokens(user)` da sesión sin mirar `isVerified` ni si tiene contraseña. `registerUserWithProfile` (`UserService.java:63`) crea cuentas con `isVerified=false` sin probar la propiedad del email, y `PasswordResetService.reset` (línea ~81) solo lo cierra si la dueña usa «olvidé mi contraseña».
- **Arreglo propuesto (el de la pregunta original):** dentro de la transacción de `googleLogin`, si la cuenta encontrada tiene `getPassword() != null` e `isVerified = false`, Google (con `email_verified`, ya exigido en la línea ~81) prueba que el email es de quien entra: marcar verificada, poner `passwordHash = null`, revocar sus `RefreshSession` (`revokeAllByUserId`) e invalidar sus `account_tokens`. Método nuevo en `EmailVerificationService` (p. ej. `claimWithGoogle`) llamado desde `googleLogin` tras `recoverIfPending`. Sin migración (`password_hash` ya admite `NULL`, como en `createGoogleUser`). Quien se registró de buena fe y no verificó queda como cuenta de Google (`PasswordResetService.requestReset`, línea ~56, ya le dice que entre con Google).
- **Alternativas:** (B) rechazar el login con Google en una cuenta con contraseña sin verificar («verifica tu email o usa “olvidé mi contraseña”»): no borra nada, pero deja fuera a la dueña real hasta que recupere; (C) pre-registro pendiente de verificar sin crear la cuenta: refactor grande de `/auth/register`, descartado.
- **Pregunta para Yago:** ¿OK a que entrar con Google sobre una cuenta sin verificar elimine su contraseña (A), o prefieres B?
- **Riesgos:** lo que la atacante haya creado antes (nombre, usuario, publicaciones si `asaltamontes.verification.enforce=false`) pasa a la dueña: aceptable, puede borrarlo o pedir moderación. Las cuentas verificadas y las de solo Google no cambian.
- **Tests:** `AuthServiceGoogleTest` y `GoogleSignupIT`: cuenta sin verificar con contraseña + Google da sesión, `isVerified=true`, `passwordHash=null`, la contraseña antigua falla en `/auth/login` y su refresh previo da 401 (falla hoy); una cuenta verificada con contraseña la conserva; una suspendida o en borrado no cambia.
- **Tamaño:** S. `security-reviewer` obligatorio.

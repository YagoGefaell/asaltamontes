# BUG-202 — Restablecer o crear la contraseña cierra las sesiones pero no los dispositivos de push

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable (lectura de código; verificar que el envío de push no depende de la sesión)
- **Área:** backend/auth
- **Tarea que lo resuelve:** PR `fix/BUG-199-201-202-account-security`
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
`backend/.../auth/service/PasswordResetService.java:362` y `PasswordCreationService.java:73` (`revokeAllByUserId`/`revokeAllByUserIdExcept` sin `pushDevices.deleteAllOf`), frente a `AuthService.revokeAllSessions:271-274` y `EmailVerificationService.claimWithGoogle:358-359`, que sí los borran («closing every session must stop the pushes to every phone she used», T42b).

## Qué pasa
Si alguien tiene acceso a una cuenta (móvil robado o sesión abierta) y la dueña recupera la contraseña, las sesiones mueren pero el dispositivo sigue registrado: seguirá recibiendo avisos (mensajes, quedadas) de la cuenta. La pantalla promete «se cerrará la sesión en todos tus dispositivos».

## Cómo reproducir
Registrar un `PushDevice`, hacer `POST /auth/reset-password` y comprobar que `push_devices` sigue teniendo la fila. Test de IT.

## Arreglo propuesto
Añadir `pushDeviceRepository.deleteAllOf(userId)` al reset y, en `PasswordCreationService`, a los dispositivos distintos del actual (o a todos si no se conserva sesión). Reutilizar `AuthService.revokeAllSessions` donde encaje.

## Resolución
Confirmado: `push_devices` no depende de la sesión. El reset y la creación de contraseña borran todos los dispositivos (`deleteAllOf`) en la misma transacción que revoca las sesiones. Un dispositivo no está ligado a una sesión, así que en la creación se borran todos y el que está en uso se vuelve a registrar al momento (`renewPushDevice` tras crearla, solo si ya tenía suscripción). Tests: `PasswordResetAndEmailChangeIT` y `PasswordCreationIT`.

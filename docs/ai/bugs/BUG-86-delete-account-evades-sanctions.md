# BUG-86 — Borrar la cuenta permite evadir sanciones

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

## Qué pasa
La purga borra las filas BANNED de comunidad, limpia la suspensión y libera el email (`deleted-xxxx@deleted.invalid`); durante el plazo no se la puede denunciar (404). Una usuaria sancionada o a punto de serlo puede pedir el borrado y volver a registrarse con el mismo email sin sanción.

## Arreglo propuesto
Guardar una huella no reversible (HMAC con pepper) del email de las cuentas purgadas con suspensión, ban o denuncias abiertas, y consultarla en registro y `findOrCreateGoogleUser`; no purgar con denuncias abiertas; permitir que el staff actúe sobre cuentas en plazo. Pendiente de decisión de Yago.

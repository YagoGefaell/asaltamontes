# BUG-86 — Borrar la cuenta permite evadir sanciones

- **Estado:** spec propuesta; Yago (2026-11-18) la deja **aplazada**: siguen pendientes sus preguntas, no implementar.
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c
- **Decisión:** [D-038 punto 5](../DECISIONS.md)

## Qué pasa
La purga borra las filas BANNED de comunidad, limpia la suspensión y libera el email (`deleted-xxxx@deleted.invalid`); durante el plazo no se la puede denunciar (404). Una usuaria sancionada o a punto de serlo puede pedir el borrado y volver a registrarse con el mismo email sin sanción.

## Arreglo propuesto
Guardar una huella no reversible (HMAC con pepper) del email de las cuentas purgadas con suspensión, ban o denuncias abiertas, y consultarla en registro y `findOrCreateGoogleUser`; no purgar con denuncias abiertas; permitir que el staff actúe sobre cuentas en plazo. Pendiente de decisión de Yago.

## Spec propuesta (pendiente de OK de Yago)
**No toca `JwtAuthFilter` ni el login.** Toca el alta (`AuthService.register`, línea ~217, y `completeGoogleSignup`, línea ~122) y la purga, con cambios aditivos. Datos personales: `security-reviewer`.
- **Qué hace hoy:** `AccountPurgeService.purge` borra las filas `BANNED` (`CommunityService.withdrawAccount`, línea ~290), `anonymise` (líneas ~174-178) limpia `suspended_*` y libera el email (`deleted-xxxx@deleted.invalid`); `ReportTargetResolver.user` (línea ~69) usa `findVisibleByUsernameIgnoreCase`, así que durante el plazo no se la puede denunciar. El staff sí puede actuar sobre denuncias ya abiertas (`AdminReportService.suspend` usa `findById`).
- **Arreglo propuesto, en dos PRs:** **86a** huella del email: tabla nueva `sanctioned_email_fingerprints` (HMAC-SHA256 del email en minúsculas con el secreto `ACCOUNT_FINGERPRINT_PEPPER`; tipo de sanción; `until` o permanente; fecha) que `purge` rellena **antes** de `anonymise` si la cuenta tenía suspensión vigente, fila `BANNED` o denuncias `OPEN` (`reports.reported_user_id`). `register` y `completeGoogleSignup` la consultan tras el bloqueo por email (`lockAndFindByEmail`): si coincide, la cuenta nueva nace con la misma suspensión (o se rechaza el alta, a elegir por Yago) y se audita. **86b** no purgar con denuncias abiertas, con un tope (p. ej. 30 días más) para no retener datos sin límite, y poder denunciar a una cuenta en plazo (staff).
- **Alternativas descartadas:** guardar el email en claro (choca con el borrado de D-025 y la RGPD); hash sin secreto (se invierte con diccionario); impedir el borrado a las sancionadas (tiene derecho a irse).
- **Variables nuevas:** `ACCOUNT_FINGERPRINT_PEPPER` en `.env.example`, `docker-compose.yml` y README. Migración nueva (probada con datos) y limpieza de huellas caducadas.
- **Preguntas para Yago:** ¿qué cuenta como sanción (suspensión sí; ban de comunidad; denuncia abierta)? ¿Cuánto se guarda la huella de una suspensión permanente? ¿Se hereda la suspensión o se rechaza el alta? ¿Hay que mencionarlo en la política de privacidad (D-028)?
- **Riesgos:** no frena a quien use otro email (es una barrera, no una identificación); falsos positivos por denuncias abiertas maliciosas.
- **Tests:** purgar una cuenta suspendida crea la huella; el alta normal y la de Google con ese email heredan la sanción o fallan (falla hoy); sin sanción no cambia nada; el email en claro no queda en ninguna tabla; una huella caducada se limpia; con denuncia abierta no se purga y sí tras el tope.
- **Tamaño:** L (dividir en 86a M + 86b S).

# T24g — Crear contraseña en una cuenta que solo usa Google

- **Estado:** hecho. Backend: `POST /api/users/me/password/google-reauth` y `POST /api/users/me/password`. Frontend: Ajustes → Seguridad → Crear contraseña. Se entra con **nombre de usuaria** y contraseña: el login no acepta email (ver la pregunta en la PR)
- **Fase:** 4 — Seguridad y cuentas
- **Depende de:** T24e (reautenticación propia con Google), T24f (pantalla «Cambiar contraseña»), T24b (avisos por correo y revocación de sesiones)
- **Rama sugerida:** `feat/T24g-google-only-create-password`
- **Cierra bugs:** —
- **Tamaño:** M. Toca la autenticación (D-012): **aditivo**, sin sustituir nada. `security-reviewer` obligatorio.
- **Origen:** Yago, 2026-11-18. Encaja con BUG-083: una cuenta a la que Google le borra la contraseña puede crear otra por aquí.

## Objetivo
Que quien entró siempre con Google pueda **entrar también con email o usuario y contraseña**, sin perder lo que ya tiene.

## Alcance
- **Frontend (Ajustes → Seguridad):** si la cuenta **no tiene contraseña**, la fila muestra «Crear contraseña»; si la tiene, «Cambiar contraseña» (T24f). Pantalla nueva con contraseña y confirmación, validadas como en el registro (mismas reglas y mensajes), y el paso de reautenticación con Google, con el mismo patrón de T24e/T24c2 (borrar cuenta). `DESIGN.md` y `/ui-review`.
- **Backend:** endpoint nuevo `POST /api/users/me/password` (o el que siga el estilo vecino) que **solo acepta cuentas sin contraseña**; exige la prueba de reautenticación **reciente** con Google **reutilizando el flujo de T24e** (no se inventa otro: mismos `nonce`/`auth_time`/ventana de tiempo). Valida la contraseña con el validador del registro, guarda el hash, **revoca las demás sesiones** (se conserva la actual) y **envía un correo de aviso** («se ha creado una contraseña en tu cuenta»). Sin migración (`password_hash` ya admite `NULL`).
- El campo de «contraseña actual» no existe aquí (no hay): la reautenticación con Google es la prueba de identidad.

## Criterios de aceptación
- [ ] Una cuenta solo-Google ve «Crear contraseña»; una con contraseña ve «Cambiar contraseña».
- [ ] Sin reautenticación reciente con Google el endpoint responde con el mismo error que el resto de acciones sensibles; con ella, crea la contraseña y la usuaria puede entrar con email y con usuario.
- [ ] Una cuenta que ya tiene contraseña no puede usar el endpoint (usa el cambio de T24f).
- [ ] Se revocan las demás sesiones y se envía el correo de aviso.
- [ ] La contraseña no aparece en logs, ni en Sentry (D-043), ni en respuestas.

## Tests requeridos
- Unitarios del servicio (cuenta con/sin contraseña, reautenticación caducada, contraseña inválida).
- IT del endpoint (permisos, revocación de sesiones, correo, login posterior con email y usuario). Reutilizar el contexto único de los IT (BUG-134).
- Vitest de la fila de Ajustes y de la pantalla (ambos estados, errores, reautenticación).

## Fuera de alcance
- Quitar o cambiar el método de entrada con Google; TOTP (T45c).

## Riesgos
- Reautenticación mal reutilizada = tomar una cuenta con una sesión robada. Se cubre con la ventana de T24e y el aviso por correo.

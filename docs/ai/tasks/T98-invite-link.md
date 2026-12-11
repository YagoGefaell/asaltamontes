# T98 — Enlace de invitación con el código puesto

- **Estado:** hecho
- **Fase:** Lanzamiento (D-080) · **Área:** acceso · **Prioridad:** alta · **Tipo:** feature
- **Decisión:** D-080.2 (códigos solo desde el panel, compartidos como enlace)
- **Depende de:** — (T25a/b hechas)
- **Rama sugerida:** `feat/T98-invite-link`
- **Tamaño:** S

## Objetivo
En la fase cerrada, la administración da a cada coordinadora un código con varios usos, y ella lo pasa a unas pocas personas de su zona. Hoy hay que escribir el código a mano. Con un enlace que ya lo traiga, invitar por WhatsApp es un toque.

## Contexto
- Códigos: `InviteService` y `/api/admin/invites` (solo ADMIN, `max_uses`, caducidad, nota y revocación), creados desde `pages/admin/AdminInvites.jsx`. El código se muestra **una sola vez** al crearlo.
- Registro: `pages/access/Register.jsx` (campo de código si el modo es `INVITE_ONLY`) y la entrada con Google (`useGoogleEntry.js` → `RegisterFromGoogle.jsx`, que ya pasa `inviteCode` por el estado de la ruta).

## Alcance
### Frontend
- `/register?invite=CÓDIGO` (y la ruta de acceso que corresponda) rellena el campo de código. Si entra con Google, el código se conserva hasta `RegisterFromGoogle`.
- Si ya tiene sesión, el enlace no hace nada raro: va a Inicio.
- En `AdminInvites`, al crear un código: icono de copiar junto al código, que copia el enlace, mientras se muestra esa única vez (revisión de Yago en #452).
- El código no se guarda en `localStorage` más allá del flujo de registro.
### Backend
- Nada: el canje y sus límites son los de T25a.

## Fuera de alcance
- Que las coordinadoras generen sus propios códigos (descartado en D-080.2).
- Unirse a una comunidad al registrarse con el código. Si se quiere, ficha aparte.

## Criterios de aceptación
- [x] Abrir el enlace sin sesión lleva al registro con el código puesto, tanto con correo como con Google.
- [x] Un código no válido da el mismo error neutro de siempre (T25a).
- [x] La administración copia el enlace al crear el código.

## Tests requeridos
- `Register.test.jsx` y `GoogleSignup.test.jsx` con `?invite=`; `AdminInvites.test.jsx` («Copiar enlace»). `/ui-review` del registro y del panel.

## Notas y riesgos
- El código en la URL puede quedar en el historial del navegador o en vistas previas de WhatsApp. Es aceptable, porque cada código tiene un número máximo de usos y se puede revocar. La vista previa (Open Graph) del registro no debe incluir el código.

## Implementación
- T25b ya dejaba hecho lo principal: `/register?invite=` rellena el campo y quita el código de la barra de direcciones, el botón de Google lo lleva a `RegisterFromGoogle` y `AdminInvites` ya copiaba el enlace. Con sesión, `PublicOnlyGuard` manda a Inicio.
- Esta tarea cierra el hueco que quedaba: si caduca el token de Google o elige «Prefiero registrarme con otro email», el código vuelve con ella al registro (solo en el estado de la ruta). Y añade los tests del enlace.
- Sin Open Graph en `/register` (el `index.html` no lleva `og:`) y `Referrer-Policy: strict-origin-when-cross-origin`: el código no sale en vistas previas ni en el `Referer` a terceros.

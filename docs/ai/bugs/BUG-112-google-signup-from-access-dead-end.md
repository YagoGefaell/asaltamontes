# BUG-112 — Google en Access/Login no permite crear cuenta y el mensaje no lleva a ninguna parte

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/auth
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-07, Yago, preparando la demo privada en el VPS (primera cuenta de admin)

## Dónde
- `frontend/src/pages/access/Access.jsx:16-20` (`handleGoogleError`) y el botón de la línea 58
- `frontend/src/pages/access/Login.jsx:29` y el botón de la línea 53
- Referencia del flujo correcto: `frontend/src/pages/access/Register.jsx:104-119` (`handleGoogleSignup`, `checkBeforeGoogle`)

## Qué pasa
"Continuar con Google" aparece en tres pantallas, pero solo en **Crear cuenta** (`/register`) se puede dar de alta una cuenta nueva. En **Access** (`/`) y **Login** (`/login`) el botón llama a `POST /auth/google` sin `inviteCode` ni `acceptedTermsVersion`, así que con un email sin cuenta el backend lo rechaza siempre:

- `REGISTRATION_MODE=INVITE_ONLY` (la configuración de la demo): `400 INVITE_REQUIRED` (`InviteService.redeemForGoogle`). Access y Login no tienen campo para el código.
- `REGISTRATION_MODE=OPEN`: `400 TERMS_REQUIRED` (`LegalService.requireCurrent` en `UserService.findOrCreateGoogleUser`). Access y Login no tienen la casilla de términos.

El backend se comporta bien: crear la cuenta exige código y aceptar los términos, y como todo va en una sola transacción, la invitación no se gasta. El problema está en el frontend:

1. Los dos errores se muestran con el mismo texto: *"No hay ninguna cuenta con ese email. Créala desde «Crear cuenta» (con tu código de invitación, si te hace falta)."* Con `OPEN`, lo que falta son los términos, no un código, así que el texto despista.
2. Es un callejón sin salida. El texto no tiene enlace, no lleva a `/register` y no explica que allí hay que meter el código y marcar los términos **antes** de volver a pulsar Google. El código OAuth ya se ha gastado, así que hay que repetir todo el login de Google.
3. Es el camino que más va a usar una invitada: entra en `/`, ve "Continuar con Google" y lo pulsa. Le pasó al propio Yago al crear la cuenta de admin. Con el registro cerrado por invitación, a todas las amigas que reciban un código y lo intenten desde la pantalla de inicio les ocurrirá lo mismo.

## Cómo reproducir
1. Con `REGISTRATION_MODE=INVITE_ONLY` (o `OPEN`), abre `/` con una cuenta de Google cuyo email no esté registrado.
2. Pulsa **Continuar con Google** y elige esa cuenta.
3. Aparece el mensaje en rojo, sin enlace, y la persona no sabe qué hacer.
4. En `/register`, si mete el código (si hace falta), marca los términos y pulsa Google, la cuenta se crea bien.

Test que lo demuestra (a añadir): en `Access.test.jsx` / `Login.test.jsx`, simular que `loginWithGoogle` lanza `{ code: 'INVITE_REQUIRED' }` y `{ code: 'TERMS_REQUIRED' }` y comprobar que la usuaria acaba en `/register` con el aviso (ahora se queda en la misma pantalla con el texto genérico).

## Arreglo (decisión de Yago, 2026-11-09, PR #284)
Primero se probó solo frontend (redirigir a `/register` con un aviso, y después una hoja de términos antes de Google). Yago lo descartó: **la primera vez que alguien entra con Google no se crea la cuenta**, sino que pasa por el formulario de registro normal, sin el botón de Google y con los campos rellenados desde Google, y ahí pone el código de invitación y acepta los términos. Ver [D-036](../DECISIONS.md).

- `POST /auth/google` con una cuenta existente entra como siempre. Con un email sin cuenta no crea nada: responde `200 { signupRequired: true, signupToken, email, fullName, suggestedUsername }`. El `signupToken` es un JWT firmado con la clave de siempre (`JwtUtil`), de 15 minutos, con `typ=google-signup` y sin `sub`: ni el filtro de la API ni el WebSocket ni el refresh lo aceptan, y solo lo lee el endpoint siguiente.
- `POST /auth/google/complete` (`signupToken`, `username`, `fullName`, `inviteCode`, `acceptedTermsVersion`) aplica las mismas reglas que el registro (invitación según el modo, términos, validación y unicidad del username) y crea la cuenta de Google (email verificado, sin contraseña). Es la única vía de crear una cuenta de Google. Token caducado o manipulado: `400 GOOGLE_SIGNUP_INVALID`; email que ya tiene cuenta: `409`. Límite por IP propio, el mismo que el registro (`registerPerMinute`).
- Frontend: tras el resultado «registro pendiente» se navega a `/register` con el estado solo en el router (nada en la URL ni en `localStorage`); `RegisterFromGoogle` muestra el formulario con email bloqueado, nombre y username sugeridos, código (si `INVITE_ONLY`) y casilla de términos obligatorios. Sin estado, `/register` es el registro normal.
- Se retiran `INVITE_REQUIRED` (backend y frontend), la hoja `GoogleTermsSheet`, `askTerms` y `onBeforeLogin`.

Tests: `GoogleSignupIT` (backend), `GoogleSignup.test.jsx` y `auth.service.test.js` (frontend).


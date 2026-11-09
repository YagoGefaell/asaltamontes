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

## Arreglo propuesto
Solo frontend, sin cambios de API ni de backend:

- En Access y Login, cuando el error sea `INVITE_REQUIRED` o `TERMS_REQUIRED`, **navegar a `/register`** pasando el aviso en el estado del router (p. ej. `navigate('/register', { state: { fromGoogle: true } })`).
- En Register, si llega ese estado, mostrar arriba un aviso claro y no un error. Por ejemplo: *"Aún no tienes cuenta. Para crearla con Google, escribe tu código de invitación, acepta los términos y vuelve a pulsar «Continuar con Google»."* Si el modo es `OPEN`, el mismo texto sin la parte del código. El modo ya se conoce por `GET /auth/registration-mode`.
- Opcional: poner el foco en el campo del código, o en la casilla de términos si no hay código.
- Descartado: añadir el campo de código y la casilla de términos a Access. Duplica el formulario de registro en la pantalla de entrada y la complica para quien ya tiene cuenta, que es el caso más habitual.

Seguir `docs/ai/DESIGN.md` para el aviso y pasar `/ui-review / /login /register`.

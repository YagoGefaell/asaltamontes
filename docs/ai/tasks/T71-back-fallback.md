# T71 — La flecha «atrás» siempre lleva a algún sitio

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro (arreglo de uso, intercalado)
- **Depende de:** nada
- **Rama sugerida:** `feat/T71-back-fallback`
- **Tamaño:** S–M (una PR)
- **Origen:** Yago, 2026-12-01. Abre la app desde la notificación de un mensaje y la flecha «atrás» del chat no hace nada, porque no hay una pantalla anterior a la que volver.

## Objetivo
Tocar «atrás» nunca debe dejarte donde estás ni sacarte de la app. Si hay una pantalla anterior **dentro de la app**, la flecha vuelve a ella. Si no la hay (entrada desde una notificación, un enlace compartido, una recarga o la app recién abierta), va a un **destino fijo** de esa pantalla: su «padre lógico».

## Contexto (estado del código al escribir la ficha)
- `shared/hooks/useBack.js` ya tiene un destino alternativo (`fallback`), lo usan unas 20 pantallas. Pero decide si hay pantalla anterior con `location.key !== "default"`, y eso falla:
  - React Router solo da la clave `"default"` a la **primera** entrada. En cuanto el arranque hace un `navigate(..., { replace: true })` o un `<Navigate replace>` (guardas como `AuthGuard`/`PublicOnlyGuard`, la sesión que se restaura, la ruta índice que va a `/home`), la entrada sigue siendo la primera del historial pero ya tiene otra clave. `useBack` cree entonces que hay pantalla anterior, llama a `navigate(-1)` y no pasa nada (o sale de la app en el navegador).
  - React Router guarda en `window.history.state.idx` la posición de la entrada en **su** historial: es 0 en la primera y se mantiene en los `replace`. Ese es el dato fiable.
- **Chat** (`pages/messages/Messages.jsx`, `handleLeaveChat`): si el chat se abrió «desde fuera» hace `navigate(-1)` sin alternativa. `openedFromOutsideRef` también se basa en `location.key !== "default"`.
- `utils/routing.jsx`, `navigationHelpers.goBack`: usa `window.history.length > 1`, que cuenta también páginas de fuera de la app y las entradas anteriores de la pestaña. Comprobar si se usa; si no, eliminarlo.
- **Notificación push** (`public/push-sw.js`, `openApp`):
  - Con una ventana de la app abierta: la enfoca y le manda `NAVIGATE_MESSAGE`; `PushBridge` hace `navigate(url)` (push).
  - Sin ventana: `clients.openWindow(path)`, es decir, una entrada nueva sin pantalla anterior. En iPhone (PWA) es lo normal, porque la app suele estar cerrada.

## Alcance
### Frontend
- **Un solo criterio para «¿hay pantalla anterior en la app?»**: `window.history.state?.idx > 0` (helper `canGoBackInApp()` en `shared/hooks/`, con tests). Con `MemoryRouter` (tests) no existe `history.state`; el helper debe poder simularse, o hay que llevar la cuenta de entradas en un contexto propio si así queda más limpio. Lo usan `useBack`, el chat y cualquier otro `navigate(-1)` de la app. Que no quede ningún `navigate(-1)` suelto: `grep "navigate(-1)"` solo puede salir dentro del helper.
- **`useBack(fallback)`**: con pantalla anterior, `navigate(-1)`; sin ella, `navigate(fallback, { replace: true })`, como hoy.
- **Destino de cada pantalla** (su padre lógico; revisar los que ya existen y completar los que falten):

  | Pantalla | Destino |
  |---|---|
  | Chat abierto (`/messages` con conversación) | Lista de chats (`/messages`) |
  | Lista de chats, notificaciones | Inicio |
  | Quedada (`/events/:id`) y su edición | Quedadas (`/events`); la edición, a la ficha de su quedada |
  | Comunidad y sus pantallas internas | Comunidades / la ficha de la comunidad |
  | Publicación (`/posts/:id`) | Inicio |
  | Perfil de otra usuaria, seguidoras/seguidos | Inicio (hoy `/search`; Buscar ya no está en la barra, T63) / el perfil |
  | Ajustes y subpantallas | Perfil / Ajustes (como hoy en `SettingsLayout`) |
  | Denuncia, legales | Inicio |
  | Panel de administración | Como hoy |

- **Chat desde una notificación**: «atrás» lleva a la lista de chats y desde ahí a Inicio, nunca a una pantalla en blanco ni fuera de la app.
- **No cambia** lo que ya funciona: con pantalla anterior, «atrás» sigue volviendo exactamente a ella, con su scroll (T53d) y el chat abierto desde una comunidad, una quedada o un perfil sigue volviendo allí.

### Fuera de alcance
- El gesto o botón «atrás» del sistema en Android (lo gestiona el navegador o la PWA, no la flecha).
- Cambiar qué abre cada notificación (la URL del push).

## Criterios de aceptación
- [x] Abriendo la app desde la notificación de un mensaje (app cerrada), la flecha del chat lleva a la lista de chats, y la de esta a Inicio.
- [x] Lo mismo con una quedada, una publicación o una comunidad abiertas desde una notificación o un enlace: la flecha lleva a su destino de la tabla.
- [x] Tras una recarga o un enlace con redirección de sesión, la flecha también funciona: es el caso de `replace` en la primera entrada.
- [x] Navegando dentro de la app, «atrás» vuelve a la pantalla anterior como hoy.
- [x] No queda ningún `navigate(-1)` fuera del helper.

## Tests requeridos
- Unitarios del helper: `idx` 0, `idx` > 0, sin `history.state`.
- `useBack`: primera entrada con clave distinta de `"default"` (tras un `replace`) va al destino, no a `navigate(-1)`. Es el test que falla con el código actual.
- `Messages`: chat abierto como primera entrada, «atrás» va a `/messages`; abierto desde otra pantalla, vuelve a ella.
- Probarlo en el iPhone con una notificación real (lo hace Yago; anotar en la PR).

## Cómo quedó
- `shared/hooks/canGoBackInApp.js`: `canGoBackInApp(location)` lee `history.state.idx` (con `MemoryRouter`, en los tests, cae en la clave) y `goBackInApp(navigate, location, fallback)`. Los usan `useBack` y el chat; ya no queda ningún `navigate(-1)` fuera de ahí.
- Destinos que cambian: perfil de otra usuaria → Inicio (antes Buscar); seguidoras/seguidos → el perfil; editar una quedada → su ficha. Los demás ya coincidían con la tabla.
- `navigationHelpers` (`utils/routing.jsx`) no lo usaba nadie y se ha eliminado.
- Falta la prueba en el iPhone con una notificación real (Yago).

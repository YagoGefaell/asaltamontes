# T44 — Autenticación para clientes móviles

- **Estado:** **En pausa (D-051, 2026-11-30)**, junto con T43. Antes: propuesta, **esperando el OK de Yago antes de programar** (toca la autenticación, D-012)
- **Fase:** App móvil nativa y beta (D-037)
- **Depende de:** —
- **Rama sugerida:** `feat/T44a-mobile-refresh-token`, `feat/T44b-native-google-login`
- **Cierra bugs:** —
- **Tamaño:** M (dos PRs)
- **Origen:** D-037 (2026-11-09): la app de React Native (T43) no puede usar la cookie de refresh de la web

## Objetivo
Que la app nativa inicie sesión, mantenga la sesión y entre con Google, **extendiendo** la autenticación actual sin cambiar cómo funciona la web.

## Contexto
- `auth/controller/AuthController.java`: `/auth/login`, `/auth/register`, `/auth/google` y `/auth/google/complete` devuelven el access token en el cuerpo y el refresh token en una **cookie httpOnly** (`CookieUtil.refreshToken`). `/auth/refresh` y `/auth/logout` leen el refresh de esa cookie. Sesiones de refresh en `RefreshSession` (T06), revocables.
- Google: la web envía un **código OAuth** (`GoogleLoginRequest.code`) que el backend canjea por un ID token (`GoogleAuthService.exchangeCodeForIdToken`) y verifica (`googleTokenVerifier`). Registro en dos pasos con token firmado de 15 minutos (D-036).
- En una app nativa las cookies no son fiables ni el sitio adecuado para el refresh: se guarda en el almacenamiento seguro del sistema (Keychain/Keystore, con `expo-secure-store`). Google prohíbe su login dentro de un WebView: hay que usar el SDK nativo, que entrega un ID token (y opcionalmente un `serverAuthCode`) emitido para los clientes OAuth de iOS y Android.

## Alcance (propuesta)

### T44a — Refresh token en el cuerpo para clientes móviles
- El cliente declara que es la app (cabecera, p. ej. `X-Client: mobile`, o campo en la petición; se decide con Yago). Para ese cliente:
  - login, registro, Google y `google/complete` devuelven también el `refreshToken` en el cuerpo y **no** ponen cookie;
  - `/auth/refresh` y `/auth/logout` aceptan el refresh en el cuerpo (además de la cookie, que sigue igual para la web).
- **Rotación del refresh en cada uso para la app** (devuelve uno nuevo y revoca el anterior; si se presenta uno ya rotado, se revoca toda la sesión). Aumenta la seguridad de un token que vive en el dispositivo. A valorar si se aplica también a la web.
- Misma duración, revocación y límites que hoy (reset de contraseña y borrado de cuenta siguen cerrando todas las sesiones).
- La web no cambia: sin la marca de cliente móvil, todo funciona exactamente igual.

### T44b — Google nativo
- Variante de `POST /auth/google` (o campo nuevo en `GoogleLoginRequest`) que acepta el **ID token** del SDK nativo y lo verifica con el mismo `googleTokenVerifier`, aceptando como audiencia los clientes OAuth de iOS y Android además del web (variables nuevas `GOOGLE_IOS_CLIENT_ID`, `GOOGLE_ANDROID_CLIENT_ID` → `.env.example`, `docker-compose.yml`, README). Alternativa: canjear el `serverAuthCode` por el camino actual. Se decide al refinar.
- Mismo resultado que hoy: cuenta existente → tokens; email nuevo → registro pendiente con token firmado y `/auth/google/complete` (D-036).
- Reautenticación reciente para borrar la cuenta desde la app: tener en cuenta T24e/BUG-87 (si `auth_time` no llega, pedir un inicio de sesión nuevo de verdad).

## Fuera de alcance
- Cambiar la autenticación de la web (cookie httpOnly) o sustituir el diseño de T06 (D-012).
- Las pantallas de acceso de la app → T43, fase 1.
- Login con Apple: **ojo**, App Store exige «Iniciar sesión con Apple» si la app ofrece otro login social (Google). Se decide con Yago antes de enviar a revisión (T43, fase 8); si se hace, es una tarea aparte con el mismo patrón que T44b.

## Criterios de aceptación
- [ ] Con la marca de cliente móvil: login, registro, Google y refresh funcionan sin cookies, con el refresh en el cuerpo y rotado en cada uso.
- [ ] Reutilizar un refresh ya rotado revoca la sesión.
- [ ] Sin la marca: la web funciona exactamente igual (tests existentes en verde, sin cambios en ellos).
- [ ] El ID token de Google se acepta solo con las audiencias configuradas, nunca con un ID token de otra app.
- [ ] El refresh nunca aparece en logs ni en errores.

## Tests requeridos
- Integración de cada endpoint con y sin la marca de cliente móvil; rotación y detección de reutilización; logout por cuerpo; ID token con audiencia válida y no válida (verificador simulado); reset de contraseña y borrado de cuenta siguen revocando las sesiones de la app.

## Notas y riesgos
- Cambio en autenticación: **propuesta para el OK de Yago (D-012)** y **`security-reviewer`** en las dos PRs.
- Un refresh en el dispositivo es más expuesto que una cookie httpOnly si el móvil está comprometido: se mitiga con almacenamiento seguro del sistema, rotación y revocación desde Ajustes (lista de sesiones, si se quiere más adelante).

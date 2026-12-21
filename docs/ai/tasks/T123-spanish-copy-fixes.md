# T123 — Textos: todo en español y en el tono de la app

- **Estado:** pendiente
- **Fase:** Arreglos de interfaz aprobados · 1. Lo que ve quien llega
- **Depende de:** —
- **Rama sugerida:** `fix/T123-spanish-copy-fixes`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Quitar el error de acceso en inglés y los textos que suenan a formulario, y llamar a las cosas igual en toda la app.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/07.png`, `laminas/10.png`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- El error de acceso llega del servidor y la app lo muestra tal cual. Precedente: [BUG-046](../bugs/BUG-046-community-errors-in-english.md), que tradujo los de comunidades en el servidor.
- `CommunityJoinButton` se usa en Buscar (`features/search/components/CommunityRow.jsx`), Inicio y Comunidades. En el perfil de comunidad la propietaria no ve este botón.
- El título de Solicitudes no cabe hoy: necesita 319 px y tiene 314 (a 390 px de ancho) o 284 (a 360).
- «Capitana» es el nombre en la interfaz desde [T65](T65-community-page-and-wall.md).

## Alcance
| Ahora | Después | Dónde |
|---|---|---|
| Invalid username or password | La usuaria o la contraseña no son correctas | Servidor: `InvalidUsernameOrPasswordException.java`, `AuthenticationProviderImpl.java` (líneas 34 y 45) |
| El nombre completo es requerido | Escribe tu nombre completo | `utils/validation.js` |
| El nombre de usuaria es requerido | Escribe tu nombre de usuaria | `utils/validation.js` |
| El email es requerido | Escribe tu email | `utils/validation.js` |
| La contraseña es requerida | Escribe tu contraseña | `utils/validation.js` |
| La confirmación de contraseña es requerida | Repite tu contraseña | `utils/validation.js` |
| El nombre de la comunidad es requerido. | Escribe el nombre de la comunidad | `pages/communities/components/CommunityCreatorPanel.jsx:75` |
| Ejemplo del campo: Usuario | Ej.: lucia_corre | `features/auth/components/RegisterForm.jsx:55`, `features/auth/components/LoginForm.jsx:22`, `pages/access/RegisterFromGoogle.jsx:140` |
| Propietaria (en Buscar) | Capitana | `shared/components/CommunityJoinButton.jsx:13` |
| Solicitudes de seguimiento (título de la pantalla) | Solicitudes | `pages/notifications/FollowRequests.jsx:46` |

- El error de acceso se puede cambiar en el servidor (recomendado, como en BUG-046) o traducir en la app. El texto de reserva de `features/auth/services/auth.service.js:30` («Usuario o contraseña incorrectos») pasa a ser el mismo.
- Cambiar el valor por defecto de `CommunityJoinButton` afecta también a Inicio y Comunidades: es coherente con lo aprobado, aunque solo se vio en Buscar.

## Fuera de alcance
- «Propietaria» **se mantiene** en los ajustes de la comunidad y en los textos legales. La administración no entra.
- La fila de Notificaciones que lleva a Solicitudes conserva «Solicitudes de seguimiento».
- `validation.js:59` («Este campo es requerido») y `:69` («… es requerido»): Yago no los ha revisado. A 2026-12-21 solo los usan las pruebas, no se ven en ninguna pantalla. No tocarlos; si alguna pantalla empieza a usarlos, preguntarle antes.
- El botón «Moderadora» de `CommunityJoinButton`: no se ha aprobado cambiarlo.

## Criterios de aceptación
- [ ] Ningún texto de la primera columna aparece en las pantallas indicadas.
- [ ] El error de acceso es el mismo con una usuaria que no existe y con una contraseña mala.
- [ ] «Solicitudes» se lee entero a 390 y a 360 px.
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- Actualizar `validation.test.js`, `CommunityCreatorPanel.test.jsx` y `auth.service.test.js`; revisar `Notifications.test.jsx` (no debería cambiar).
- Si se cambia en el servidor: prueba del `detail` del 401 de acceso.

## Notas y riesgos
- Si se toca el servidor, solo el mensaje: ni flujo ni clases de autenticación (D-012). Pasa `security-reviewer`.
- `CommunityJoinButton.jsx:87` lleva el `aria-label` «Eres propietaria de esta comunidad»: con el botón diciendo «Capitana», conviene que digan lo mismo (sugerencia, no parte de lo aprobado).

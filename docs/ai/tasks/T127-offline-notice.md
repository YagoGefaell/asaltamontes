# T127 — Sin conexión: un aviso que se entienda y permita reintentar

- **Estado:** pendiente
- **Fase:** Arreglos de interfaz aprobados · 3. Lo ocasional
- **Depende de:** T122 (reutiliza su aviso)
- **Rama sugerida:** `feat/T127-offline-notice`
- **Cierra bugs:** —
- **Tamaño:** M

## Objetivo
Que al quedarse sin red la app lo diga en español y deje reintentar, igual en todas las pantallas.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/01-a.png`, `laminas/01-b.png`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- Siete pantallas enseñan errores técnicos en inglés: «Failed to fetch» o, en modo avión, «No internet connection». Quedadas, comunidad y Miembros no ofrecen reintentar. Perfil repite el aviso tres veces.
- `lib/api-client.js` (líneas 223–236) crea «Request timeout» (`code: 'TIMEOUT'`) y «No internet connection» (`code: 'NETWORK_ERROR'`). «Failed to fetch» lo pone el navegador y llega sin código. «Request timeout» se dedujo del código, no se vio en pantalla.
- Varias pantallas reciben solo el texto del error (`setError(err.message)`, p. ej. en `features/events/hooks/useEvents.js`, `useEvent.js` y `useEventsInBounds.js`), y así no se distingue un caso del otro.

## Alcance
### Frontend
Un mismo aviso (el de T122) en las siete: título de la tabla, texto «Revisa tu conexión e inténtalo de nuevo.» y botón «Reintentar».

| Pantalla | Título | Dónde |
|---|---|---|
| Inicio | No se ha podido cargar el inicio | `pages/home/Home.jsx:163` |
| Quedadas (calendario) | No se han podido cargar las quedadas | `features/events/components/EventsCalendar.jsx:130` |
| Comunidades | No se han podido cargar tus comunidades | `pages/communities/Communities.jsx:208` |
| Comunidad | No se ha podido cargar la comunidad | `pages/communities/CommunityProfileDetail.jsx:78` |
| Miembros | No se ha podido cargar la lista de miembros | `pages/communities/CommunityMembers.jsx:93` |
| Perfil propio | No se ha podido cargar tu perfil | `pages/profile/ProfileSections.jsx` (`ErrorBox`) |
| Ficha de quedada | No se ha podido cargar la quedada | `pages/events/EventDetail.jsx:258` |

- Conservar el tipo de error hasta la pantalla, no solo su texto.
- **Perfil:** tiene tres secciones con su propia carga. Si fallan todas por conexión, un solo aviso que las reintenta todas.
- **Ficha:** conserva su segundo botón, «Ver quedadas».
- **Mapa de Quedadas** (`features/events/components/EventsMapSection.jsx`): no estaba en la maqueta, pero también muestra el texto del error. Revisarlo.

## Fuera de alcance
- Los errores del servidor con explicación propia («no existe», «no tienes acceso»): deben seguir diciéndolo.
- El fallo al cargar **la página siguiente** de una lista: es [BUG-219](../bugs/BUG-219-failed-next-page-hides-loaded-list.md).
- Uso sin conexión o caché en disco (fuera de T36 y T26).

## Criterios de aceptación
- [ ] Con la red cortada y en modo avión, ninguna de las siete pantallas muestra texto en inglés y todas permiten reintentar sin recargar.
- [ ] Un 404 o un 403 no muestra el aviso de conexión.
- [ ] En Perfil, si fallan las tres secciones por conexión, sale un solo aviso y «Reintentar» las recarga todas.
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- Una prueba por pantalla con fallo de red (aviso y reintento) y una con 403 o 404 donde aplique.
- `api-client.test.js`: los fallos de red se reconocen sin mirar el texto, también el del navegador.

## Notas y riesgos
- No comparar por texto: cada navegador escribe el suyo.
- La maqueta no cubre que en Perfil falle solo una sección: proponerlo en la PR.
- Toca `Home.jsx` y `ProfileSections.jsx`, igual que BUG-219: mejor con ese bug ya mergeado. No hacer en paralelo con T124 ni T128 (ficha).

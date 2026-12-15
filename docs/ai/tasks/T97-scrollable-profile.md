# T97 — Perfil desplazable por secciones

- **Estado:** hecho (T97a #464, T97b). La cuadrícula de publicaciones queda a la espera de que Yago la confirme
- **Fase:** B · **Área:** perfil · **Prioridad:** media · **Tipo:** reajuste
- **Propuesta:** brief P-1 a P-3 (perfil de corredora) · **Decisión:** D-079 (sustituye a D-072.1, P-2 y P-3), D-072.2–3, D-053.5
- **Depende de:** T90 (API y pantallas de quedadas asistidas, #445)
- **Rama sugerida:** `feat/T97-scrollable-profile`
- **Tamaño:** L, en dos PRs (ver «División»)

## División
- **T97a** (rama `feat/T97a-scrollable-profile`):
  - maqueta `docs/ai/design/t97/perfil.html`;
  - perfil sin pestañas, con las secciones Quedadas y Comunidades;
  - sus pantallas «Ver todas»: `/me/events`, `/users/:username/events`, `/me/communities` y `/users/:username/communities`;
  - las publicaciones pasan, tal cual, a la última sección (sin pestañas no hay otro sitio). Los borradores, en `/me/events`, con una línea «N borradores ›» en la sección.
- **T97b:**
  - publicaciones: que carguen al acercarse con el scroll (hoy cargan al abrir el perfil) y, si Yago lo confirma, en cuadrícula;
  - al volver de un «Ver todas» o de una quedada, misma altura del scroll (T53d).
  - **Hecho así:** la sección Publicaciones enseña su esqueleto y no pide nada hasta quedar a unos 400 px de la pantalla (`useLoadMoreOnView`, el mismo umbral que «Cargar más»); sin `IntersectionObserver`, carga al abrir. La altura se guarda por entrada del historial (`useScrollRestore`, en `sessionStorage`, como T53d) y, al volver con «atrás», se repone mientras la página crece hasta llegar, hasta que ella toque la pantalla o pasen 3 s. Una visita nueva al perfil empieza arriba. La cuadrícula no se ha hecho: sigue la lista, hasta que Yago la confirme.

## Objetivo
Hoy el perfil se ve como un Instagram: pestañas Publicaciones · Quedadas · Comunidades. Con D-079 pasa a ser un perfil de corredora: al hacer scroll se van viendo resúmenes de su actividad. Cada sección tiene un botón para ver el detalle, como los perfiles de Duolingo (la referencia es la estructura, no el aspecto). Las publicaciones pasan a una sección más, al final.

## Contexto
- `frontend/src/pages/profile/Profile.jsx`:
  - cabecera con Seguidoras · Siguiendo;
  - `ProfileFirstSteps` en el propio perfil (D-069);
  - `ProfileTabs.jsx` con las tres pestañas.
- **T90 (#445)** ya da:
  - `attendedCount` y `canViewAttended` en `GET /api/users/{username}` (y `attendedCount` en `/api/users/me`);
  - `GET /api/users/{username}/events/attended`;
  - las pantallas `/me/attended` y `/users/:username/attended` (`AttendedEvents.jsx`), sin enlace.
- Endpoints que ya existen para el resto:
  - `GET /api/users/{username}/events` (próximas que organiza, D-023);
  - `GET /api/users/{username}/communities` (comunidades públicas);
  - publicaciones del perfil (`PostQueryRepository.PROFILE_VISIBLE`).
- Modelo cercano: la ficha de comunidad sin pestañas (D-053.5, T65a).

## Alcance
### Frontend
- **Cabecera** igual que hoy: avatar, Seguidoras · Siguiendo (públicos, D-079), nombre, bio y acciones.
- **Fuera las pestañas** (`ProfileTabs`). Debajo de la cabecera (y de «Primeros pasos» en el propio perfil), secciones en este orden. Cada una lleva título corto, resumen y, si hay más, «Ver todas»:
  1. **Quedadas:**
     - el número de quedadas a las que ha ido, visible para todo el mundo;
     - un botón a la lista (`/me/attended`, `/users/:username/attended`) si `canViewAttended`;
     - debajo, las 2–3 próximas que organiza, con «Ver todas» a una pantalla con la lista completa.
  2. **Comunidades:** fila horizontal y «Ver todas».
  3. **Logros:** no existe hasta Q3. No se reserva hueco.
  4. **Publicaciones:** cuadrícula al final, con «Cargar más» o scroll infinito, como hoy.
- **Sección vacía:**
  - en un perfil ajeno, no se muestra;
  - en el propio, `EmptyNote` con un enlace solo cuando haya una acción clara (p. ej. «Busca una»).
  - Quedadas en el propio perfil, sin ninguna asistida: sin el título «Quedadas», solo la línea «Aún no has ido a ninguna quedada. Busca una». Los borradores y «Organizas» siguen saliendo si los hay (Yago, PR #464).
- **Perfil privado sin aprobación:** solo la cabecera, como hoy (D-025).
- **Pantallas de detalle «Ver todas»:** reutilizan `EventCard`, `LoadMore` y `EmptyNote`, como `AttendedEvents.jsx`.
- **Rutas:** `/me/...` y `/users/:username/...`, con `useBack` (T71).

### Backend
- En principio, nada: se reutilizan los endpoints de arriba. Si el resumen necesita «las N primeras» con un total, basta con `size` pequeño y `totalElements`, sin endpoint nuevo.

## Fuera de alcance
- Logros (Q3), recuerdos y fotos de quedada (T89, D-3 del brief), panel de Strava (P-5).
- Campos nuevos de la cabecera del brief P-1 (ritmo, terreno, objetivo): ficha aparte si Yago los quiere.
- Cambiar quién ve qué: las reglas son las de D-025, D-072.2–3 y D-079.

## Criterios de aceptación
- [ ] El perfil, propio y ajeno, no tiene pestañas ni filtros. Las secciones aparecen al hacer scroll en el orden de arriba.
- [ ] El número de quedadas asistidas se ve en la sección Quedadas. El botón a la lista solo lo ven ella y sus amigas.
- [ ] Seguidoras y Siguiendo siguen en la cabecera, también en un perfil privado.
- [ ] Cada sección con más contenido del que cabe tiene «Ver todas», que lleva a su pantalla y vuelve al perfil.
- [ ] En un perfil ajeno no aparecen secciones vacías. No hay textos de relleno.
- [ ] Un perfil privado sin aprobación muestra solo la cabecera.

## Tests requeridos
- `Profile.test.jsx`: orden de las secciones, botón de asistidas según `canViewAttended`, secciones vacías y perfil bloqueado.
- Pantallas de detalle nuevas (lista, vacío, cargar más).
- `/ui-review` de `/me`, de un perfil ajeno (amiga, no amiga, privado) y de cada «Ver todas», a 390 y 360 px, en claro y oscuro.

## Notas y riesgos
- **Maqueta antes de programar** (UX-23): enseñar a Yago la estructura con capturas antes de rehacer el perfil entero.
- Rendimiento: varias secciones son varias peticiones. Que cada una cargue por su cuenta, con su `Skeleton`, y que las publicaciones carguen al acercarse con el scroll.
- Al quitar las pestañas cambia el «atrás» que hoy restaura la pestaña. Comprobar que vuelve a la misma altura del scroll (T53d).

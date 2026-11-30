# T53 — Buscar: mosaico según la forma de cada foto y visor con scroll

- **Estado:** **Obsoleta en la Fase Q2 (D-052, 2026-11-30)**: Explorar (mapa + lista) sustituirá a Buscar y a su mosaico. Lo hecho se queda hasta entonces; no se invierte más. Antes: T53a hecha (dimensiones en `MediaUrlsDto`); T53b y T53c pendientes (spec 2026-11-18, revisión de Yago en iPhone)
- **Fase:** Octava ronda (2026-11-18)
- **Depende de:** T29d (Buscar y Explorar, hecha), T39 (scroll infinito)
- **Rama sugerida:** `feat/T53a-media-dimensions`, `feat/T53b-explore-mosaic`, `feat/T53c-explore-viewer`
- **Cierra bugs:** —
- **Tamaño:** M → 3 PRs

## Objetivo
En Buscar, sin texto, sale la cuadrícula de publicaciones para explorar. Hoy es una cuadrícula de 3 columnas con miniaturas cuadradas: las fotos verticales y horizontales se recortan y se ven mal. Yago quiere:
1. Un **mosaico** que mezcle piezas de distintas formas según la proporción de cada foto (vertical, horizontal, cuadrada), para que cada imagen se vea con su forma.
2. Que al tocar una publicación se abra un **visor a pantalla completa** en el que se sigue haciendo scroll, como en Inicio, por las publicaciones de Explorar, cargando más todo lo que se pueda.

## Contexto (main a 2026-11-18)
- `pages/search/Search.jsx` + `features/search/components/ExploreGrid.jsx`: 3 columnas, `Link` a `/posts/{id}` (`PostDetail`).
- `getExplorePostsRequest`: paginación con cursor (`nextBefore`).
- **Dimensiones:** la tabla `media` (V7) guarda `width` y `height`, pero `MediaDto(id, urls)` **no las expone**.

## T53a — Exponer la proporción de cada foto (backend)
**Hecho así:** las publicaciones no usan `MediaDto` sino `MediaUrlsDto` (`thumb`, `medium`, `large`), así que es este el que añade `width` y `height` (null en fotos antiguas sin tamaño). Sale de la misma consulta de fotos de la página (`LEFT JOIN Media`), sin consultas nuevas. La subida (`POST /api/media`) también los devuelve.
- `MediaDto` añade `width` y `height`, los del original procesado. Se rellenan en la proyección que ya existe, sin consultas nuevas por foto (test con `StatementCounter`).
- No es un dato personal ni revela nada; las URLs siguen firmadas (T23d1).
- Contrato `docs/api-contract-v1.json` actualizado. Tests: el DTO de una publicación con foto vertical y otra horizontal trae sus dimensiones.

## T53b — Mosaico (frontend)
**Hecho así:** empaquetado voraz en orden: cada publicación va a la primera celda libre. Una horizontal que no cabe en la última columna pasa a cuadrada; así no se reordena nada y no quedan huecos. Posiciones explícitas en CSS Grid y filas tan altas como ancha es una columna (`100cqw`). No hay icono de «varias fotos» (hoy no existe).
- Clasifica cada publicación por la proporción de su **primera foto**:
  - **Vertical:** alto/ancho ≥ 1,2.
  - **Horizontal:** ≤ 0,83.
  - **Cuadrada:** el resto.
  - Sin dimensiones (datos antiguos), cuadrada.
- **Patrón de mosaico** de 3 columnas con piezas de 1×1, 1×2 (vertical, ocupa dos filas) y 2×1 (horizontal, ocupa dos columnas), con CSS Grid (`grid-auto-flow: dense`).
  - El orden de las publicaciones se respeta en lo posible; se permite reordenar dentro de un bloque pequeño para que no queden huecos.
  - El reparto es **determinista** para un mismo listado: no cambia al volver atrás ni al cargar más. «Aleatorio» en el sentido de variado, no de que se mueva.
- Cada pieza usa la miniatura adecuada (`thumb` para 1×1, `medium` para las grandes) con `object-fit: cover`. Como la pieza tiene la forma de la foto, el recorte es mínimo.
- Las publicaciones con varias fotos llevan el icono de «varias» en la esquina, como hoy si existe.
- Tests de Vitest:
  - Clasificación por proporción.
  - Sin huecos con secuencias de formas variadas.
  - Determinismo: misma entrada, mismo mosaico.
  - Al cargar más, no se reordena lo ya pintado.
- `/ui-review` a 390 y 360 px.

## T53c — Visor de Explorar con scroll (frontend)
**Hecho así:** ruta `/search/explore/:postId` sin barra inferior. Explorar pasa a `useInfiniteQuery` (`useExplorePosts`, clave `explorePosts`, `staleTime` 5 min) compartido por el mosaico y el visor. Empieza en la tocada y debajo van las siguientes, sin las anteriores (la opción simple que permitía la ficha). Si la publicación no está en Explorar, se abre `/posts/:id`. El fondo es el de la página (negro en oscuro), no negro también en claro. **T53d:** al volver del visor, el mosaico recupera la posición de scroll (guardada en `sessionStorage` al tocar la pieza).
- Al tocar una pieza se abre una **subpantalla** (ruta propia, p. ej. `/search/explore/:postId`, para que «atrás» vuelva al mosaico en la misma posición):
  - **Fondo negro**, sin barra inferior (DESIGN: como el chat abierto).
  - Solo una flecha atrás discreta arriba, sin título ni el texto de la publicación en la cabecera.
  - Las publicaciones se pintan con el mismo `PostCard` de Inicio (autora o comunidad, foto, me gusta, comentarios, texto debajo).
  - Empieza en la publicación tocada y deja hacer **scroll vertical** hacia abajo por las siguientes de Explorar.
- **Las mismas publicaciones que se cargaron en Buscar, en el mismo orden**, sin pedirlas otra vez. Se comparte la caché (TanStack Query, T36, con la misma clave que el mosaico) y, al llegar al final, se carga la página siguiente con el mismo cursor (scroll infinito, T39). Así el mosaico también tiene esas publicaciones nuevas al volver.
- Hacia arriba, desde la publicación tocada: también se puede subir a las anteriores, sin saltos de scroll. Si es complicado, empezar con la tocada arriba y las siguientes debajo, y dejarlo anotado.
- Entrar desde un enlace directo (sin caché): carga Explorar desde el principio y coloca la publicación pedida arriba, o abre `/posts/:id` si ya no está en Explorar.
- Tests de Vitest:
  - Abre en la publicación tocada.
  - No vuelve a pedir lo cargado.
  - Carga más al final.
  - Atrás vuelve al mosaico con la posición.
  - Sin barra inferior.
- `/ui-review`.

## Fuera de alcance
- Vídeos.
- Recomendaciones nuevas para Explorar: el orden es el que da hoy el backend.

## DESIGN.md
Añade la regla del visor de Explorar en «Buscar» y quita la de «cuadrícula de 3 columnas cuadradas» si existe.

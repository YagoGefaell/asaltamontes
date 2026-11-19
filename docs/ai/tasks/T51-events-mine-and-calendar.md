# T51 — Quedadas: «Todas | Mías» en vez de filtros y calendario de verdad

- **Estado:** T51a hecha; T51b hecha (PR apilada sobre #359; datos: `GET /api/events` con `from`/`to` del mes, paginado hasta completar, sin endpoint nuevo) (spec 2026-11-18, revisión de Yago en iPhone)
- **Fase:** Octava ronda (2026-11-18)
- **Depende de:** #322 y #326 (lista agrupada por días, «Ahora» y bloque de fecha, hechas). Mejor después de T52, que quita el nivel del filtro
- **Rama sugerida:** `feat/T51a-events-mine-toggle`, `feat/T51b-events-calendar`
- **Cierra bugs:** —
- **Tamaño:** M → 2 PRs

## Objetivo
La pestaña Quedadas sigue viéndose fea y el filtro no convence a Yago. Lo que hace falta es poco: **ver todas las quedadas o solo las mías**, y un **calendario** para verlas por días.

## Contexto (main a 2026-11-18)
- `pages/events/Events.jsx`: en la cabecera, filtro (con contador), lista/mapa y `+`.
- `features/events/components/EventFilters.jsx`: hoja con Fechas, Tipo, Nivel, Ciudad y el interruptor «Solo mis quedadas». `utils/eventFilters.js`: `EMPTY_FILTERS = { date, type, level, city, mine }`.
- Backend: `GET /api/events` ya acepta `from`, `to`, `type`, `level`, `city`, `organizer`, `attending`, `q`… «Solo mis quedadas» se envía hoy como `attending=me` (`events.service.js`, `buildEventsQuery`).
- DESIGN.md, «Quedadas» (2026-11-04): icono de filtro en la cabecera que abre la hoja. **Esta tarea lo sustituye.**

## T51a — «Todas | Mías» y fuera la hoja de filtros
- **Se quita la hoja de filtros** y su icono de la cabecera.
- Debajo de la cabecera, un **selector de dos opciones compacto**: «Todas» y «Mías» (las que organizo o a las que voy, incluida la lista de espera). Usa `ui/Tabs` o chips, lo que mejor encaje con DESIGN. No es un control a todo el ancho que ocupe una franja: ≤ 44 px, y nada más antes de la primera quedada.
- «Mías» incluye las pasadas recientes, en una sección «Anteriores» al final o tras un «Ver anteriores», para poder volver al chat o las fotos de una quedada reciente.
- La búsqueda por texto, tipo o ciudad queda en **Buscar** (T29d), que ya busca quedadas. No se pierde nada.
- La elección «Todas | Mías» se recuerda en la sesión (estado de la URL `?view=mine` o `sessionStorage`), no entre dispositivos.
- Backend: comprueba con un IT que `attending=me` devuelve las que organizo, aquellas a las que voy y las de la lista de espera. Si falta alguna, ajústalo de forma aditiva. Si algún parámetro deja de usarse en el front, **no se quita** del API en esta tarea.
- Tests:
  - Vitest: el selector cambia la consulta.
  - Vitest: «Mías» muestra organizadas, apuntada y en espera.
  - Vitest: no queda ningún resto de la hoja de filtros.
  - `/ui-review` de las dos vistas.

## T51b — Vista calendario
- Tercera vista junto a lista y mapa: el icono de la cabecera pasa a ser un **selector de vista** (lista · calendario · mapa), con 1 icono que abre un menú o 3 iconos pequeños; la PR propone el que quede mejor a 360 px.
- **Calendario mensual** propio, sin librería pesada: si se propone una, justificar el tamaño en KB.
  - Semanas de lunes a domingo, en español.
  - Hoy marcado.
  - Cada día con quedadas lleva un **punto**, o dos o tres si hay varias, en `--secondary`, como el bloque de fecha.
  - Se pasa de mes deslizando o con flechas.
- Al **tocar un día**, debajo del calendario sale la lista de las quedadas de ese día, con las mismas tarjetas de la lista. Al abrir, el día seleccionado es hoy, o el próximo día con quedadas.
- Respeta «Todas | Mías» (T51a).
- Datos: `GET /api/events?from=<inicio de mes>&to=<fin de mes>` paginado hasta completar el mes, o un endpoint ligero `GET /api/events/calendar?month=YYYY-MM` que solo devuelva `{fecha: número}` para los puntos (la PR elige y lo justifica midiendo).
  - Quedadas en curso: cuentan en su día de inicio (D-038.2).
  - Zona horaria: `Europe/Madrid` para decidir el día.
- Tests:
  - Vitest: puntos en los días correctos, cambio de mes, al tocar un día la lista, día inicial.
  - Si hay endpoint nuevo: IT con quedadas de varios meses, bloqueos y privacidad, sin buscar en listados globales (BUG-131).
  - `/ui-review` a 390 y 360 px, claro y oscuro.

## Fuera de alcance
- Sincronizar con el calendario del móvil: ya existe el `.ics` por quedada.
- Vista semanal.

## DESIGN.md
Actualiza la sección «Quedadas»: sin hoja de filtros, «Todas | Mías» y lista · calendario · mapa.

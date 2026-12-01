# T56 — Quedadas: nada de apuntarse a las pasadas, fuera la lista y mejor filtro y calendario

- **Estado:** **Se reformula en Q2 (D-052, 2026-11-30)**: el calendario pasará a ser un filtro de fecha de Explorar. En Q1 nada (BUG-150 descartado por Yago el 2026-12-01). Antes: T56a hecho (`feat/T56a-events-past`; el botón dice «Ya ha empezado», porque el detalle ya muestra «En curso»); T56b hecho (`feat/T56b-events-views`): sin filtro; todas las quedadas, las suyas destacadas (D-047, revisión de #387)
- **Fase:** novena ronda (Yago revisando la app, 2026-11-19)
- **Depende de:** T51 (hecha)
- **Rama sugerida:** `feat/T56a-…`, `feat/T56b-…`
- **Cierra bugs:** —
- **Tamaño:** M → dos PRs

## Objetivo
Lo que ha visto Yago:
- se puede intentar apuntarse a quedadas que ya pasaron, y siguen apareciendo;
- el selector «Todas | Mías» no queda bien;
- la lista por días sobra: basta con el calendario y el mapa;
- en el calendario, los círculos no están centrados y las quedadas no se ven bien.

## Contexto
- Backend: `EventService.requireOpen` ya rechaza apuntarse en cuanto la quedada **empieza** (409 «El evento ya ha empezado»). `FINISHED` se deriva con `EventSchedule.isOver`: al acabar o, si no tiene fin, **12 h después del inicio**.
- Frontend: `AttendButton.jsx` solo deshabilita con `status === 'FINISHED'`. Entre el inicio y el fin, o durante esas 12 h, ofrece «Apuntarme» y el servidor responde con error. Ese es el fallo que se ve.
- `pages/events/Events.jsx`: vistas `list | calendar | map` y pestañas `Todas | Mías` (T51a); la sección «pasadas recientes» de «Mías» vive en la lista.
- `EventsCalendar.jsx`, `useMonthEvents.js`, `utils/calendar.js` (T51b): el mes completo, incluidos los días pasados.

## Alcance
### T56a — Pasadas
- `AttendButton`: si `startsAt <= ahora` (empezada o terminada), no hay botón de apuntarse. Muestra «En curso» o «Finalizada», deshabilitado. La regla vive en un helper de `eventFormat.js`, igual que la del backend, con tests.
- Calendario: los días pasados y sus quedadas se ven atenuados; al tocarlas se abren en solo lectura (sirven de historial).
- Mapa: solo las próximas y las que están en curso (comprobar que `useEventsInBounds` ya filtra por `from = ahora`).

### T56b — Vistas y filtro
- Fuera la vista de lista: quedan **Calendario** (por defecto) y **Mapa**. `groupEventsByDay` y la sección de «pasadas recientes» se borran si nadie más las usa.
- **Filtro (D-047, cambiado al revisar #387):** ningún botón; todas las quedadas y las suyas destacadas en turquesa. La primera idea fue un solo chip «Mías» (como los chips de filtro de DESIGN §4), al lado del cambio Calendario/Mapa y sin pestañas. Marcado, el calendario y el mapa solo muestran las suyas; sin marcar, todas. Se recuerda durante la sesión, como hoy.
- Calendario:
  - números de día y círculos centrados en su celda (`display: grid; place-items: center`, círculo de tamaño fijo y `aspect-ratio: 1`);
  - el punto o contador de quedadas centrado bajo el número;
  - el día seleccionado y el de hoy, distinguibles en oscuro y en claro;
  - la lista del día elegido debajo, con tarjetas legibles a 360 px.

## Criterios de aceptación
- [ ] No se ofrece «Apuntarme» en una quedada empezada o terminada (y el servidor sigue rechazándolo).
- [ ] Sin vista de lista; el filtro «Mías» según lo que decida Yago.
- [ ] Calendario centrado y legible: `/ui-review` en `/events` (calendario y mapa) a 360 y 390 px, en oscuro y claro.

## Tests requeridos
- Vitest del helper «se puede apuntar» (antes del inicio, en curso, terminada, cancelada) y de `AttendButton` en cada caso.
- Test de `Events.jsx`: solo dos vistas y el chip «Mías» filtra.

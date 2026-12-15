# T84 — Etiquetas de quedada y filtros de búsqueda

- **Estado:** en curso (T84a hecha; T84b en PR; faltan T84c y T84d)
- **Fase:** B · **Área:** recomendación, quedadas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P14 · **Decisión:** D-066.6, T4
- **Depende de:** T64a (formulario guiado)
- **Ajuste (D-074.3):** los filtros van en la **búsqueda** de quedadas (barra superior), no en la pestaña Quedadas: el calendario y el mapa siguen sin filtro (D-047.2) hasta Explorar (Q2).
- **Rama sugerida:** `feat/T84-event-tags-filters` (T84a) · `feat/T84b-event-tags-filters-ui` (T84b)
- **Tamaño:** M → dividida en dos PRs

## Sub-PRs
| Sub | Qué | Estado |
|---|---|---|
| **T84a** | Backend: migración, lista de etiquetas, panel (API), etiquetas al crear/editar (también series), en tarjeta y ficha, filtros de `GET /api/events` | hecho (PR) |
| **T84b** | Frontend: chips en el paso «Cómo» al crear/editar, etiquetas en tarjeta y ficha | hecho (PR) |
| **T84c** | Frontend: fila de filtros en la búsqueda de quedadas (nivel, terreno, ritmo, horario, etiqueta) | pendiente |
| **T84d** | Frontend: pantalla del panel de etiquetas (lista, añadir, renombrar, desactivar) | pendiente |

## Alcance
- Migración: `tags` (`slug`, nombre, orden, activa) con la semilla de D-066.6 (principiantes, intervalos, cuestas, largas, trail técnico, asfalto, con café, de noche, con carrito, fin de semana) y `event_tags` (máximo 3 por quedada).
- Panel: añadir, renombrar y desactivar etiquetas.
- Crear/editar quedada: chips de etiquetas (paso «Cómo»).
- `GET /api/events`: filtros nuevos `level`, `terrain`, `pace` (compatible: sin ritmo = todos), `tag`, `timeOfDay` (mañana/tarde/noche, en la zona horaria de la quedada). Índices medidos.
- Búsqueda de quedadas (barra superior): fila de filtros con chips (nivel, terreno, ritmo, horario, etiqueta). La pestaña Quedadas (calendario y mapa) no cambia (D-047.2).
- Tarjeta y ficha muestran las etiquetas.

## T84a — backend (hecho)
- **BD (V66):** `tags` (`slug` fijo y único, `name` único sin mayúsculas, `position`, `active`) con la semilla en el orden de D-066.6; `event_tags` (PK `event_id, tag_id`, `ON DELETE CASCADE` desde `events`, `RESTRICT` desde `tags`) e índice `(tag_id, event_id)`. Una etiqueta nunca se borra: se desactiva.
- **API:**
  - `GET /api/event-tags` → activas `[{slug, name}]` en orden.
  - Panel (solo ADMIN, como las zonas): `GET /api/admin/event-tags` (todas, con `eventCount`), `POST` (`name`, `position?`, `active?`; el slug sale del nombre), `PUT /api/admin/event-tags/{slug}` (renombrar, reordenar, desactivar; el slug no cambia).
  - `CreateEventDto.tags` / `UpdateEventDto.tags`: slugs; máximo 3, solo de la lista activa (400 si no). En el PATCH sustituye la lista entera; `null` o `[]` la vacía.
  - Series: la plantilla guarda los slugs; cada ocurrencia nueva toma las que sigan activas; editar la serie las cambia en las que vienen.
  - `EventDetailsDto.tags` y `EventSummaryDto.tags`: solo las activas, en el orden de la lista (una consulta más por página, sin N+1).
  - `GET /api/events`: `level` (ese nivel + `ALL` + sin nivel; `level=ALL` solo las de todos los niveles), `terrain`, `pace` (s/km, 120–1200: sin ritmo sale siempre; con rango, si cae dentro; un extremo abierto no limita), `tag` (slug activo), `timeOfDay` (`MORNING` 05–13:59, `AFTERNOON` 14–19:59, `EVENING` 20–04:59, hora local de la quedada). Se combinan entre sí y con los demás filtros; la visibilidad va siempre en la consulta.
- **Índices medidos** (PG 17, 400 000 quedadas, 64 000 por venir, 500 000 filas en `event_tags`): página con todos los filtros ~11–19 ms; recuento con etiqueta + horario 44 ms (13,6 ms sin filtros nuevos). Los filtros nuevos se evalúan sobre las filas de la ventana de fechas, que ya acotan `idx_events_starts_at`/`idx_events_ends_at`; la etiqueta usa la PK de `event_tags`. No hace falta índice para nivel, terreno, ritmo ni horario.

## T84b–d — frontend
Dividido en tres PRs para que cada una se revise en poco tiempo.
- **T84b (hecho):** crear/editar: chips de etiquetas en el paso «Cómo», en «Más detalles · opcional» (máximo 3, de `GET /api/event-tags`; con tres elegidas, el resto se desactiva). El PATCH manda la lista entera solo si cambia (`[]` las quita). Tarjeta completa: una línea discreta «Cuestas · Con café» bajo los chips (la compacta no las lleva). Ficha: una fila deslizable de chips bajo los datos.
- **T84c:** búsqueda de quedadas (barra superior): fila de chips nivel, terreno, ritmo, horario y etiqueta → parámetros de T84a. Calendario y mapa sin cambios (D-047.2).
- **T84d:** panel: pantalla de etiquetas (lista, añadir, renombrar, desactivar).
- Tests de componentes y `/ui-review` a 390 px claro y oscuro.

## Criterios de aceptación
- [x] Solo se pueden usar etiquetas de la lista activa. (T84a)
- [x] Los filtros se combinan y respetan la visibilidad. (T84a)
- [x] Una quedada sin ritmo sale con cualquier filtro de ritmo. (T84a)
- [ ] Chips, tarjeta, ficha, filtros de búsqueda y panel en la app. (T84b)

## Tests requeridos
- IT de filtros (combinaciones, sin ritmo, `ALL`), del panel: `EventTagsIT` (T84a). Componentes. `/ui-review` (T84b).

# T87 — Primera quedada sin miedo: anfitriona, «primera vez» y ficha práctica

- **Estado:** pendiente
- **Fase:** B · **Área:** quedadas, onboarding · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P3 (brief A-7) · **Decisión:** D-067.1
- **Depende de:** T79 (saber si es su primera asistencia), T62b (ficha)
- **Rama sugerida:** `feat/T87-first-event`
- **Tamaño:** M

## Alcance
- Migración: `events.host_id` (anfitriona, nulo), campos opcionales `meeting_point_photo_media_id`, `what_to_bring`, `has_stop` (con texto, p. ej. «café al final»), `regroup_point`.
- La organizadora elige anfitriona entre las apuntadas (o a sí misma); la anfitriona sale en la ficha con un distintivo.
- «Primera quedada»: en la lista de asistentes (solo con sesión) y aviso «X viene por primera vez» a organizadora y anfitriona al apuntarse alguien sin asistencias confirmadas previas.
- Ficha: bloque «Qué saber» con foto del punto, qué llevar, duración, parada y reagrupamiento, y «Bienvenidas principiantes» / «Nadie se queda atrás» destacados cuando apliquen.
- Formulario: esos campos en la sección secundaria visible.

## Criterios de aceptación
- [ ] La anfitriona solo puede ser una apuntada (o la organizadora); si se desapunta, el puesto queda vacío y se avisa a la organizadora.
- [ ] El aviso de primera vez llega solo a organizadora y anfitriona.
- [ ] Sin sesión no se ve la anfitriona ni la marca de primera vez (D-067.2).

## Tests requeridos
- IT de anfitriona y del aviso; componentes de la ficha y del formulario. `/ui-review`.

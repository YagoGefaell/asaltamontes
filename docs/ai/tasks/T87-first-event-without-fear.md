# T87 — Primera quedada sin miedo: anfitriona, «primera vez» y ficha práctica

- **Estado:** en curso (T87a hecha; T87b pendiente)
- **Fase:** B · **Área:** quedadas, onboarding · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P3 (brief A-7) · **Decisión:** D-067.1
- **Depende de:** T79 (saber si es su primera asistencia), T62b (ficha)
- **Rama sugerida:** dividida: `feat/T87a-first-event` (backend), `feat/T87b-first-event-front` (frontend)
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

## División (refinada 2026-12-14)
Demasiado para una PR: backend primero, frontend después (apilada si la primera no ha entrado).

### T87a — Backend (`feat/T87a-first-event`)
- Migración **V62** (V60 y V61 están reservadas por PRs abiertas): `events.host_id` (FK `users`, `ON DELETE SET NULL`), `meeting_point_photo_media_id` + `meeting_point_photo_url` (patrón T17c, subida propia con propósito `EVENT_IMAGE`; se registra en la limpieza de huérfanas y en el borrado de cuenta), `what_to_bring` (300), `has_stop` (no nulo, `false`) + `stop_note` (120), `regroup_point` (200).
- `PUT /api/events/{id}/host` `{ username | null }`: quien puede editar la quedada; solo alguien `GOING` (o la organizadora), visible y sin bloqueo con quien elige; no en canceladas ni terminadas. Con el bloqueo de la quedada, como `join`/`leave`.
- Al perder la plaza la anfitriona (se desapunta, pasa a «Puede que sí», bloqueo, expulsión, borrado de cuenta: todo pasa por `cancelAttendance`) el puesto queda vacío y la organizadora recibe `EVENT_HOST_LEFT`.
- «Primera vez»: no ha ido `GOING` a ninguna otra quedada publicada que ya haya empezado, salvo las marcadas como «no fue». Las sin confirmar cuentan como ida, para no tomar por novatas a las que fueron antes de que existiera «¿Fuiste?» (T79).
  - `EventAttendeeDto.firstTime` en la lista de asistentes (siempre con sesión; nunca para la organizadora).
  - `EVENT_FIRST_TIMER` («X viene por primera vez») solo a organizadora y anfitriona, al conseguir plaza (al apuntarse o al salir de la lista de espera). Se agrupa por quedada mientras no se lee (como `EVENT_JOINED`, T40c: «Ana y 2 más vienen por primera vez»; índice en V62). `EVENT_JOINED` sigue llegando a la organizadora como antes.
- Detalle (`EventDetailsDto`, siempre con sesión): `hostUsername`, `hostFullName`, `hostPictureUrl` (nulos si hay un bloqueo en medio), `meetingPointPhotoUrl`, `whatToBring`, `hasStop`, `stopNote`, `regroupPoint`. La ficha pública (`PublicEventDto`) no cambia (D-067.2).
- Crear y editar (PATCH) aceptan los campos de «Qué saber».

### T87b — Frontend (`feat/T87b-first-event-front`)
- Ficha: anfitriona con distintivo; bloque «Qué saber» (foto del punto, qué llevar, duración, parada, reagrupamiento) y «Bienvenidas principiantes» (nivel `BEGINNER`) / «Nadie se queda atrás» destacados.
- Lista de asistentes: marca «Primera quedada»; la organizadora elige anfitriona desde la lista.
- Formulario: los campos de «Qué saber» en la sección secundaria visible.
- Textos de `EVENT_FIRST_TIMER` y `EVENT_HOST_LEFT` y su sitio en Ajustes → Notificaciones.

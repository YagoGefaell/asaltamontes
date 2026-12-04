# T79 — Confirmación de asistencia («¿Fuiste?»)

- **Estado:** en curso (T79a y T79b hechas; falta T79c, la tarjeta en Inicio)
- **Fase:** A (la primera de la fase) · **Área:** quedadas, métricas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P2 (brief D-1) · **Decisión:** D-063, D-052.11
- **Depende de:** —
- **Rama sugerida:** dividir: `feat/T79a-attendance-backend`, `feat/T79b-attendance-front`
- **Tamaño:** L (2 PRs; `security-reviewer` en T79a: datos de asistencia por persona)

## Objetivo
Saber quién fue de verdad. Es el requisito de todas las métricas (`METRICAS.md`), de la puerta de la Fase A, de las series (T80), de los logros y de los informes a marcas.

## Contexto
- `event_attendees` (`GOING/WAITLIST/MAYBE/CANCELLED`, `joined_at`); «celebrada» = inicio + `duration_min`, o 3 h (D-052.11), hoy sin guardar.
- Recordatorios: `EventReminder` y `NotificationListener` (patrón de tarea programada con `*_sent_at`).

## Alcance
### T79a — Backend
- Migración: `event_attendees.attended boolean NULL` (nulo = sin confirmar), `attended_source varchar` (`SELF`/`ORGANIZER`), `attended_at`; `events.celebrated_at` (cuándo se lanzó el «¿Fuiste?»).
- Tarea programada: al celebrarse una quedada publicada no cancelada, marca `celebrated_at` y notifica `EVENT_DID_YOU_GO` a las `GOING` (push + bandeja).
- `PUT /api/events/{id}/attendance` (ella: sí/no) desde la celebración hasta 7 días después, solo si estaba `GOING`. No pisa una marca de la organizadora.
- `PUT /api/events/{id}/attendees/{username}/attendance` (organizadora, o capitanas si está firmada) durante 7 días; prevalece sobre la de la usuaria.
- La lista de asistentes de una quedada celebrada devuelve el estado de asistencia solo a la organizadora y las capitanas; el resto ve «N fueron» (agregado).
### T79b — Frontend
- Notificación y ficha: tarjeta «¿Fuiste a [quedada]?» (Sí / No) en la ficha celebrada y en la franja de Inicio de sus próximas.
- Organizadora: en la ficha celebrada, lista de apuntadas con marcar o corregir (Fue / No fue), durante 7 días.

## Fuera de alcance
- Álbum y recuerdo (T89), logros (después del despliegue), Strava (Q4).

## Criterios de aceptación
- [ ] A la hora de celebrarse, las `GOING` reciben «¿Fuiste?»; las `MAYBE`, `WAITLIST` y `CANCELLED`, no.
- [ ] Quien no contesta queda «sin confirmar» (nulo), distinto de «no».
- [ ] La marca de la organizadora prevalece; pasados 7 días nadie cambia nada.
- [ ] Ninguna otra usuaria ve quién fue y quién no.

## Tests requeridos
- IT de la tarea (una sola notificación, también con dos réplicas: bloqueo o `UPDATE … WHERE celebrated_at IS NULL`), de los dos endpoints (plazos, prioridad, permisos) y de la visibilidad de la lista. Componentes. `/ui-review`.

## T79c — «¿Fuiste?» en Inicio (refinada 2026-12-04)
La notificación lleva a la ficha, pero quien no la abre se olvida. Inicio debe recordarlo sin ocupar sitio cuando no toca.

### Backend
- `GET /api/events/attendance/pending`: las quedadas en las que ella estaba `GOING`, ya **celebradas** (`celebrated_at`), **sin cancelar**, dentro de los **7 días** para contestar y **sin respuesta** (`attended IS NULL`). Como mucho 3, de la más reciente a la más antigua. Mismas reglas de visibilidad que la ficha (`canView`, bloqueos).
- Respuesta mínima: `[{ id, title, startsAt, timezone }]`. Nada de asistentes ni cifras.
- Una sola consulta, con índice parcial si hace falta (`event_attendees (user_id) WHERE status = 'GOING' AND attended IS NULL`). Medirla.

### Frontend
- En Inicio, encima de la franja «Próximas cerca de ti»: una tarjeta compacta por quedada pendiente, «¿Fuiste a «Rodaje del sábado»?» con **Sí, fui** / **No pude ir** (el mismo `PUT /attendance` de T79a). Al contestar desaparece.
- Sin quedadas pendientes no sale nada (D-053.2: en Inicio no hay estados vacíos).
- Reutiliza `DidYouGoCard` en su versión compacta; textos mínimos (D-075.4).

### Fuera de alcance
- Recordatorio push a los X días (si las métricas lo piden).

### Criterios de aceptación
- [ ] Una quedada celebrada sin contestar aparece en Inicio; al contestar (en Inicio o en la ficha) desaparece.
- [ ] No aparecen las de hace más de 7 días, las canceladas, las de «Puede que sí» ni las ya contestadas (por ella o por la organizadora).

### Tests requeridos
- IT del endpoint: los cinco casos de arriba, más bloqueo con la organizadora y cuenta de la organizadora en borrado.
- Componente de Inicio: con 0, 1 y 3 pendientes; contestar quita la tarjeta.

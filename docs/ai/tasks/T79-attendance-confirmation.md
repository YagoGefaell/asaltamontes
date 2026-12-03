# T79 — Confirmación de asistencia («¿Fuiste?»)

- **Estado:** hecho (T79a backend, T79b frontend; la tarjeta en la franja de Inicio queda para T79c)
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

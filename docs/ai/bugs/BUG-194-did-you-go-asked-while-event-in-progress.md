# BUG-194 — Sin hora de fin, «¿Fuiste?» se pregunta a las 3 h mientras la quedada sigue «En curso» (hasta las 12 h) y ya no se puede salir

- **Estado:** resuelto (Yago, 2026-12-17: unificar a 3 h; la vida del chat mantiene sus 12 h)
- **Severidad:** baja
- **Confianza:** probable (puede ser la intención de D-052.11; falta confirmarlo)
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug-hunt events)

## Dónde
`event/maintenance/EventAttendanceJob.java:63-66` (`COALESCE(duration_min..., ends_at - starts_at, interval '3 hours')`) frente a `event/domain/EventSchedule.java:12-24` (`DEFAULT_DURATION = 12 h`, usado por listados, `statusAt` y `inProgress`), y `event/service/EventService.java:1002-1005` (`leave` da 409 si `celebratedAt != null`).

## Qué pasa
Para una quedada sin duración ni fin, la aplicación la considera en curso 12 h, pero a las 3 h el job la marca como celebrada, pregunta «¿Fuiste?» a todas y, desde entonces, `leave` devuelve 409 «La quedada ya se ha celebrado» aunque la ficha siga diciendo «En curso». También se pierden las marcas del organizador de la ventana de 7 días: empiezan 9 h antes de que la quedada «termine».

## Cómo reproducir
Quedada publicada sin duración; a las 3 h y 5 min de su inicio, `GET /api/events/{id}` da `inProgress=true` y `celebratedAt` informado; `POST /api/events/{id}/leave` da 409.

## Arreglo propuesto
Usar la misma cota en los dos sitios (`EventSchedule.endOf`) o, si D-052.11 manda las 3 h, usar 3 h también como `DEFAULT_DURATION`. Test con evento sin duración a las 4 h.

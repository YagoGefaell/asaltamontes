# BUG-121 — PATCH de quedada acepta un título de solo espacios y lo guarda vacío

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`event/dto/UpdateEventDto.java` (`@Size(min = 1)` en `title`), `event/service/EventService.java:241` (`changes.title().strip()`).

## Qué pasa
Crear usa `@NotBlank`, pero el PATCH solo exige longitud mínima 1. Un título `"   "` pasa la validación, el servicio lo recorta a `""` y lo guarda (la columna es `NOT NULL`, sin `CHECK`). La quedada queda sin título en listados, notificaciones, chat y .ics (`SUMMARY:` vacío). La UI valida con `trim()`, pero la API es pública.

## Cómo reproducir
`PATCH /api/events/{id}` con `{"title":"   "}` responde 200 y el evento tiene `title: ""`.

## Arreglo propuesto
Rechazar `changes.title().isBlank()` en `update` (400 'El campo title no puede quedar vacío') o añadir `@Pattern(regexp = ".*\\S.*")` en el DTO. Test del caso.

# BUG-164 — Un test del formulario de quedadas depende del día y la hora reales

- **Estado:** resuelto (`fix/BUG-164-event-form-test-clock`)
- **Severidad:** media (rompe la CI de `main` y de todas las PRs)
- **Confianza:** confirmado (CI de #438, 2026-12-08 a las 21:01 en Madrid)
- **Área:** frontend/events (tests)
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-08, CI de la PR #438

## Dónde
`frontend/src/features/events/utils/eventFormSteps.test.js`, test «takes the community, the slot, the duration, the point and the pace of her last event».

## Qué pasa
`defaultValues` propone el mismo día de la semana y hora de la última quedada, la próxima vez que llegue, contando desde `now`. El test no le pasaba `now` y esperaba el martes 8 de diciembre a las 19:30. Solo pasaba entre el 2 y el 8 de diciembre antes de las 19:30 en Madrid. Desde entonces falla siempre.

## Arreglo
Pasarle el `NOW` fijo que ya usan los demás tests del archivo (viernes 4 de diciembre, 12:00 en Madrid).

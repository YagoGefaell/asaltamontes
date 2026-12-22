# BUG-231 — Las tarjetas de quedadas ya pasadas ofrecen «Ya vas» y salir da 409

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-22, bug hunt de quedadas (lectura de código)

## Dónde
`frontend/src/features/events/components/EventCard.jsx:114` (`if (event.status === 'FINISHED') return null` en `CardAction`) y `:168` (`cancelled = event.status === 'CANCELLED'`). `backend/.../event/dto/EventSummaryDto.java` (el resumen no tiene `status`).

## Qué pasa
`CardAction` y la tarjeta se apoyan en `event.status`, pero `EventSummaryDto` no lo envía (solo `inProgress`): los listados devuelven siempre `SCHEDULED` y `status` llega `undefined`, así que `FINISHED` nunca se cumple. Para una quedada ya terminada en la que ella iba (`myStatus` GOING o WAITLIST), `hasStarted(event)` solo se comprueba después del `if` de GOING/WAITLIST, así que la tarjeta muestra el botón «Ya vas ✓» (o «En espera»). Al pulsarlo, `useEventAttendance` pinta el cambio optimista (cuenta -1, `myStatus` CANCELLED) y el servidor responde 409 «La quedada ya se ha celebrado» (`EventService.leave`, BUG-154): parpadeo, rollback y el error bajo la tarjeta.

Pasa en todas las listas que incluyen quedadas pasadas: «Quedadas a las que fuiste» (`AttendedEvents.jsx`, donde TODAS las tarjetas de la propia usuaria son GOING), el calendario al mirar días o meses ya pasados (T56a las deja como historial), `CommunityPastEvents` y la ficha de comunidad.

## Cómo reproducir
1. Ir a una quedada, que pase (o usar una celebrada), y abrir Perfil > «Quedadas a las que fuiste».
2. Cada tarjeta enseña «Ya vas ✓». Pulsarlo: el botón cambia un instante y aparece «La quedada ya se ha celebrado».

## Arreglo propuesto
Que el resumen diga si ya terminó (campo `finished`/`status` en `EventSummaryDto`, derivado con `EventSchedule.isOver` como `inProgress`) y que `CardAction` oculte la acción cuando `finished` (o `hasStarted && !inProgress`) también para quien va. Test en `EventCard.test.jsx` con una tarjeta pasada y `myStatus: 'GOING'`. `cancelled` en la tarjeta es código muerto con listados (solo `SCHEDULED`): quitarlo o alimentarlo.

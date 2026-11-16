# BUG-124 — La posición en la lista de espera no se muestra a partir de la 51ª

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)
- **Decisión:** [D-038 punto 4](../DECISIONS.md)

## Dónde
`frontend/src/pages/events/EventDetail.jsx` (efecto de `waitlistPosition`: `size: 100`, solo página 0); tope en `EventService.getAttendees` (`MAX_PAGE = 50`) y `spring.data.web.pageable.max-page-size=50`.

## Qué pasa
El detalle obtiene la posición pidiendo `WAITLIST` con `size=100` y buscándose en esa única página, pero el servidor recorta a 50. Con más de 50 personas en espera, la usuaria en la posición 51 o posterior no se encuentra y el botón muestra 'En lista de espera' sin número. El servidor tampoco la devuelve: no está en `EventDetailsDto`.

## Cómo reproducir
Quedada con capacidad 1 y 51 personas en lista; abrirla como la nº 51.

## Arreglo propuesto
Incluir `myWaitlistPosition` en `EventDetailsDto` (consulta directa por evento y usuaria) y quitar el lookup; así además se puede restringir el listado WAITLIST (BUG-120).

## Nota (D-038 punto 4)
El arreglo de #311 (paginar la lista de espera en el front hasta encontrarse) queda sustituido: la implementación de D-038 devuelve `myWaitlistPosition` en `EventDetailsDto` y retira esa paginación. La lista de espera pasa a ser solo de la organizadora; el número de personas en espera es público.

## Actualización (2026-11-13)
Sustituido por D-038.4: la posición propia llega en `EventDetailsDto.myWaitlistPosition` (consulta directa) y el front ya no pagina la lista de espera.

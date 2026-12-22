# BUG-232 — «¿Quién fue?»: «Cargar más» pierde el botón al fallar y puede duplicar filas

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-22, bug hunt de quedadas (lectura de código)

## Dónde
`frontend/src/features/events/components/WhoWentList.jsx:39-52` (`loadMore`) y `:19-34` (efecto de recarga).

## Qué pasa
`WhoWentList` es la misma lista paginada que `Attendees` de `EventDetail.jsx`, pero no recibió lo de BUG-195 ni de 36992b77:
- Si la página siguiente falla, `catch` hace `setHasMore(false)` sin mensaje: desaparece «Cargar más» y la organizadora (o las capitanas) no puede marcar a quienes quedaban, hasta recargar la página. `Attendees` muestra el error y deja «Reintentar».
- `loadMore` concatena `result.items` sin quitar repetidas ni ignorar respuestas de una generación anterior. Si alguien sale de la lista entre páginas (un bloqueo cancela la plaza aunque la quedada ya haya pasado, o una cuenta suspendida deja de contar), el offset se desplaza, la misma persona aparece dos veces y hay dos `<li key={person.username}>` iguales (aviso de React y dos filas que marcan lo mismo).
- El efecto depende de `[event.id, open]`: tras marcar (`onChanged` recarga la quedada) la lista no se refresca.

## Cómo reproducir
Con más de 20 apuntadas y la ventana de asistencia abierta, cortar la red al pulsar «Cargar más»: el botón se va y no hay forma de pedir la siguiente página.

## Arreglo propuesto
Copiar el patrón de `Attendees`: generación (`requestRef`) para descartar respuestas viejas, dedupe por `username`, `loadMoreFailed` con «No se han podido cargar más» y `LoadMore label="Reintentar"`. Test en `WhoWentList.test.jsx` (fallo de la segunda página y página con una fila repetida).

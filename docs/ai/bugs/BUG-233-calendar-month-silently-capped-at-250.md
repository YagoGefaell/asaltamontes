# BUG-233 — El calendario de Quedadas corta el mes en 250 quedadas sin avisar

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-22, bug hunt de quedadas (lectura de código y configuración)

## Dónde
`frontend/src/features/events/hooks/useMonthEvents.js:5-6,21-25` y `backend/src/main/resources/application.properties:135` (`spring.data.web.pageable.max-page-size=50`).

## Qué pasa
El hook pide páginas de `size: 100` hasta 5 páginas y el comentario dice «500 events in a month». El servidor limita el tamaño a 50 (`max-page-size=50` y `EventService.MAX_PAGE`), así que cada página trae 50 y el bucle se detiene a las 5 páginas: **250 quedadas por mes**. Orden por inicio ascendente: lo que se pierde son los últimos días del mes, sin error ni aviso, y el calendario enseña «No hay quedadas este día». El calendario es global (todas las quedadas visibles, T56b), así que con miles de usuarias y comunidades 250 al mes es alcanzable. Además cada cambio de mes dispara hasta 5 peticiones secuenciales.

## Cómo reproducir
Con más de 250 quedadas visibles en un mes (script de datos), abrir el calendario de ese mes y mirar los últimos días: sin puntos.

## Arreglo propuesto
Pedir solo el día elegido (`from`/`to` de ese día, paginado como una lista) y los puntos del mes con un endpoint de recuentos por día, o al menos usar `size: 50` y avisar cuando `hasMore` siga siendo true tras la última página. Ajustar el comentario.

## Resolución
Arreglo mínimo en el frontend (sin endpoint nuevo ni cambios visuales): `useMonthEvents` pide páginas de 50 (el máximo del servidor) y sigue paginando hasta `hasMore = false`. El tope de páginas sube a 100 (5000 quedadas al mes) y solo frena un bucle desbocado; también se corta si una página llega vacía. Test: `useMonthEvents.test.jsx`. Si algún día el volumen lo pide, el paso siguiente es el endpoint de recuentos por día que proponía la ficha.

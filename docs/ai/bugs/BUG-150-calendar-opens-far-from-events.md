# BUG-150 — El calendario de quedadas siempre abre en el mes actual, aunque no haya quedadas hasta meses después

- **Estado:** descartado (2026-12-01, Yago: tiene sentido que el calendario abra en el mes actual aunque no haya nada)
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia). En la Fase 2 el calendario pasa a ser un filtro de Explorar (D-052)
- **Detectado:** 2026-11-30, análisis de diferencias del brief (P3)

## Dónde
`frontend/src/features/events/components/EventsCalendar.jsx:31`: `useState(() => currentMonth(now))`.

## Qué pasa
Con las únicas quedadas en marzo de 2027, el calendario abre en noviembre de 2026, vacío, y hay que pasar cuatro meses para encontrarlas.

## Cómo reproducir
Con solo quedadas futuras dentro de varios meses, abrir Quedadas.

## Arreglo propuesto
Si el mes actual no tiene quedadas futuras, abrir en el mes de la próxima (endpoint ligero o la primera del listado ordenado) y marcar ese día. Test con la próxima quedada en otro mes.

## Resolución
Descartado por Yago (2026-12-01): el calendario abre en el mes actual aunque no haya quedadas ese mes; es lo esperable. No se cambia.

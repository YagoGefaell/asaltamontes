# BUG-218 — Al refrescar las métricas, la ciudad elegida puede cambiar sola

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código (bug hunt de métricas, fusión y capitanas)

## Dónde
`frontend/src/pages/admin/AdminMetrics.jsx:74-77` y `:96-99`

## Qué pasa
La ciudad elegida se guarda como posición en `zones`, y el servidor ordena esa lista por asistentes (`AdminMetricsService`). Si al refrescar (botón o recarga automática de la consulta) cambia el orden o entra una ciudad nueva, la tabla pasa a mostrar otra ciudad sin que nadie la haya elegido.

## Cómo reproducir
Elegir la primera ciudad, hacer que otra la supere en asistentes, esperar a que caduque la caché del servidor (5 min) y pulsar «Refrescar».

## Arreglo propuesto
Guardar la selección por nombre de ciudad (con un valor aparte para «Todas» y para «Sin ciudad») y volver a «Todas» si ya no está. Test en `AdminMetrics.test.jsx`.

# BUG-217 — Las métricas parten una ciudad en dos según las mayúsculas

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código (bug hunt de métricas, fusión y capitanas)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/admin/service/AdminMetricsService.java:62`

## Qué pasa
La ciudad es `COALESCE(z.name, NULLIF(btrim(e.city), ''))` y se agrupa distinguiendo mayúsculas. `events.city` es texto libre (campo «Ciudad» del formulario), así que una quedada sin zona con «vigo» aparece aparte de «Vigo» (la zona u otras quedadas): dos chips en «Por ciudad» y las cifras de la ciudad repartidas entre ambos.

## Cómo reproducir
Dos quedadas sin comunidad, celebradas y con asistencia confirmada, una con ciudad «Vigo» y otra con «vigo»; abrir «Métricas».

## Arreglo propuesto
Agrupar por la ciudad en minúsculas y mostrar un nombre representativo (preferir el de la zona). Test en el IT de métricas.

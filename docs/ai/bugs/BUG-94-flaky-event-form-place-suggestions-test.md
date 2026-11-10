# BUG-94 — Test intermitente: sugerencias de lugares en EventForm con la suite completa

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-03, al ejecutar `npx vitest run` completo en local

## Dónde
`frontend/src/features/events/components/eventForm.components.test.jsx` — «suggests places as she types and fills the name, the city and the point with the one she picks»

## Qué pasa
Con toda la suite (94 archivos, máquina cargada) falla con `Unable to find role="option" and name /Centro Comercial Vialia/`. Ejecutado solo, pasa (2 de 2). Probablemente el debounce de la búsqueda y la respuesta simulada superan el tiempo de espera por defecto de `findByRole` (1 s) cuando la máquina va lenta.

## Cómo reproducir
`cd frontend && npx vitest run` varias veces en una máquina cargada.

## Arreglo propuesto
Controlar el tiempo con timers falsos de Vitest (avanzar el debounce de forma explícita) en lugar de depender del tiempo real. Si no es viable, ampliar el `timeout` de ese `findByRole`.

## Reaparición (2026-11-04)
Vuelve a fallar con la suite completa y con carga de la Pi en #222 y #224 (PRs que no tocan EventForm); en #224 también falló ejecutado solo. Sigue siendo BUG-94, sin bug nuevo.

# T81 — Métricas de asistencia en el panel y para coordinadoras

- **Estado:** **fusionada en [T69c](T69-product-analytics.md)** (una sola pantalla «Métricas»); el alcance de abajo se conserva como referencia y lo ejecuta T69c (revisión de coherencia, D-074, 2026-12-02)
- **Fase:** A · **Área:** métricas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** guía §5 · **Decisión:** D-063, D-052.9; definiciones en [`METRICAS.md`](../METRICAS.md)
- **Depende de:** T79a, T69a (eventos de producto), T76 (coordinadoras)
- **Rama sugerida:** `feat/T81-attendance-metrics`
- **Tamaño:** M (`security-reviewer`: cifras por comunidad para no administradoras)

## Objetivo
Ver cada semana si el producto funciona: asistentes únicas por ciudad y las demás métricas de `METRICAS.md`, y la puerta de la Fase A.

## Alcance
- Panel: bloque «Asistencia» con las métricas de `METRICAS.md` por ciudad (zona) y semana ISO, últimas 12 semanas, y la puerta de la Fase A (racha de semanas con ≥ 3 asistentes confirmadas en la quedada semanal oficial de Vigo). Caché de minutos, como `AdminStatsDto`.
- Coordinadoras: en la ficha de su comunidad oficial, «Cifras de la comunidad» (asistentes únicas / semana, quedadas celebradas, organizadoras activas), sin nombres.
- Con T69c: si comparten pantalla, una sola sección.

## Criterios de aceptación
- [ ] Las cifras salen de asistencias confirmadas; «sin confirmar» no cuenta.
- [ ] Ninguna respuesta incluye nombres ni ids de usuarias.
- [ ] Una no coordinadora no ve las cifras de la comunidad (403).

## Tests requeridos
- IT de cada métrica con datos sembrados (semanas ISO, zona horaria) y de permisos.

# T110 — Quedadas: la lista por delante del calendario

- **Estado:** descartada — Yago cerró #526 (2026-12-18): prefiere la lista mezclada con el calendario, sin más opciones de visualización. No retomar sin su dirección.
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T51b (hecha)
- **Rama sugerida:** `feat/T110-events-list-first`
- **Cierra bugs:** —
- **Tamaño:** M
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que la primera quedada se vea sin bajar, y que el calendario sea una vista más, no la portada.

## Hallazgos que cubre
- **Q-1** — [02-quedadas.md](../ui-audit/02-quedadas.md) · ![quedadas-lista](../ui-audit/img/quedadas-lista.png)

## Alcance
### Frontend
- `/events` abre en **lista** (próximas, agrupadas por día con «Mañana · …» como T59c). El calendario mensual sigue como vista alternativa del interruptor de la cabecera (lista · calendario · mapa); se recuerda la última vista en la sesión.
- Sin cambiar filtros «Todas | Mías» ni «Ver anteriores».

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Abrir `/events` muestra la primera quedada sin scroll en 390×844.
- [ ] El calendario y el mapa siguen accesibles desde la cabecera.
- [ ] Buscar una quedada sigue siendo posible desde `/events` (con o sin el control «Lista · Mapa» propuesto).
- [ ] La vista elegida se recuerda en la sesión.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Quedadas (primer resultado a la vista).. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `Events`/`EventsPage` (vista por defecto, persistencia de sesión).

## Notas y riesgos
Q-2 (control «Lista · Mapa» y quitar la lupa), decisión de Yago (2026-12-17): **la búsqueda de quedadas se queda**, se puede buscar una quedada. El implementador puede hacer igualmente la propuesta del control segmentado «Lista · Mapa» sin lupa **solo si la búsqueda sigue accesible** (p. ej. un campo o icono de búsqueda en la propia pantalla). Es una propuesta a valorar en la PR: Yago la revisa y, si no le gusta, la cierra. Si la búsqueda no cabe bien, se mantiene la cabecera de tres iconos + lupa de DESIGN §4 (T51b).

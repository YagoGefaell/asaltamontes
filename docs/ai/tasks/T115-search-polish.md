# T115 — Buscar: explorar vacío con salida y pestañas que no se cortan

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T113
- **Rama sugerida:** `feat/T115-search-polish`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que Buscar no sea un callejón sin salida para una usuaria nueva y que se vea que las pestañas se deslizan.

## Hallazgos que cubre
- **B-3** — [04-buscar.md](../ui-audit/04-buscar.md) · ![buscar](../ui-audit/img/buscar.png)
- **B-4** — [04-buscar.md](../ui-audit/04-buscar.md) · ![buscar](../ui-audit/img/buscar.png)

## Alcance
### Frontend
- Explorar vacío: una frase y **un enlace** («Aún no hay nada que descubrir. Mira las quedadas de tu zona»), sin listas añadidas (DESIGN: una frase y un enlace).
- Pestañas de resultados: degradado en el borde o acortar a «Todo · Personas · Comunidades · Quedadas» para que ninguna salga cortada a 390 px.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Sin explorar, aparece la frase con un enlace a Quedadas.
- [ ] A 390 px y 360 px ninguna pestaña se corta sin indicio de scroll.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Buscar y `EmptyNote`.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `Search` (vacío con enlace).

## Notas y riesgos
—

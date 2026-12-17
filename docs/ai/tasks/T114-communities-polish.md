# T114 — Comunidades: contador claro, fichas ajenas y «Crear quedada» para capitanas

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T114-communities-polish`
- **Cierra bugs:** No cierra BUG-203
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Pulir lista y ficha de comunidad sin convertirlas en otra pantalla de Buscar.

## Hallazgos que cubre
- **C-1** — [03-comunidades.md](../ui-audit/03-comunidades.md) · ![comunidades-lista](../ui-audit/img/comunidades-lista.png)
- **C-2** — [03-comunidades.md](../ui-audit/03-comunidades.md)
- **C-3** — [03-comunidades.md](../ui-audit/03-comunidades.md) · ![comunidad-ficha-ajena](../ui-audit/img/comunidad-ficha-ajena.png)
- **C-4** — [03-comunidades.md](../ui-audit/03-comunidades.md)

## Alcance
### Frontend
- **C-1:** sin comunidades propias, vacío de una frase con enlace a Buscar (`EmptyNote`); **no** se añade lista «Cerca de ti».
- **C-2:** primero verificar en código qué cuenta «Quedadas»; etiquetar «Próximas» o contar el total.
- **C-3:** en el hueco de «Próximas quedadas», «Aún no hay quedadas» sin más.
- **C-4:** botón secundario «Crear quedada» bajo la descripción, solo para capitanas, que abre `/events/new` con la comunidad preseleccionada.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] El contador no contradice la lista de debajo.
- [ ] Comunidad ajena sin quedadas muestra una línea, no un hueco.
- [ ] Solo capitanas ven «Crear quedada»; una persona no capitana no ve nada nuevo.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Comunidades y `EmptyNote`.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `CommunityProfileDetail` y de la lista de comunidades.

## Notas y riesgos
BUG-203 (salto de ficha al cambiar de comunidad) es un bug aparte con su propia ficha; no se mezcla aquí.

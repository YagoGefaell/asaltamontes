# T118 — Ajustes: «Legal y normas» en una fila y verificar email como aviso

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T118-settings-polish`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Ajustes centrado en Cuenta y Aplicación, con lo legal accesible pero en una sola fila.

## Hallazgos que cubre
- **S-1** — [08-ajustes.md](../ui-audit/08-ajustes.md) · ![ajustes](../ui-audit/img/ajustes.png)
- **S-2** — [08-ajustes.md](../ui-audit/08-ajustes.md) · ![ajustes](../ui-audit/img/ajustes.png)

## Alcance
### Frontend
- Cuatro filas legales (Términos, Privacidad, Cookies, Normas) → una fila «Legal y normas» que abre una lista. Siguen viviendo en Ajustes (las explicaciones, en Ajustes y no sueltas en perfiles).
- «Verificar email»: si falta, aviso arriba de la pantalla en vez de una fila fija; verificado, no aparece.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Los avisos legales siguen a un toque desde Ajustes.
- [ ] Sin fila de verificación cuando el email ya está verificado.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Ajustes (lista agrupada).. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `Settings` (fila legal, aviso condicional).

## Notas y riesgos
—

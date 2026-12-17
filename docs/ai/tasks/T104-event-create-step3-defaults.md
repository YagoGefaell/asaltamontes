# T104 — Crear quedada: paso 3 con valores por defecto razonables

- **Estado:** pendiente (firme; OK de Yago, 2026-12-17)
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T103
- **Rama sugerida:** `feat/T104-event-create-step3-defaults`
- **Cierra bugs:** —
- **Tamaño:** M
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Reducir la fricción del paso 3 (distancia, nivel y terreno obligatorios) para encuentros sociales.

## Hallazgos que cubre
- **Q-5** — [02-quedadas.md](../ui-audit/02-quedadas.md) · ![crear-quedada-3](../ui-audit/img/crear-quedada-3.png)

## Decisión de Yago (2026-12-17)
OK a la **alternativa**: los obligatorios se mantienen (promesa «sin miedo», D-067, T57b) pero con valor preseleccionado y editable, y marcando en rojo solo lo que falte; la regla del backend no cambia.

## Alcance
### Frontend
- Valores por defecto «Todos los niveles» y «Mixto», preseleccionados y editables; se siguen exigiendo (la distancia, sin valor por defecto).
- Los campos que falten se marcan en rojo al tocar «Publicar»; se quita el aviso «Falta: …» del pie si ya no aporta.
- Ritmo, plazas y «Nadie se queda atrás» se quedan como opcionales, sin ruido.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Con los valores preseleccionados, una quedada se puede publicar sin tocar nivel ni terreno; la regla del backend no cambia.
- [ ] Los valores por defecto se muestran en la ficha igual que los elegidos a mano.
- [ ] Un campo obligatorio vacío se marca en rojo y se hace scroll hasta él.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 «Crear» y la guía de formularios.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `CreateEvent` y de la validación de publicación (backend T57b si cambia la regla).

## Notas y riesgos
Si la regla cambia en backend es una migración de reglas de validación, no de esquema.

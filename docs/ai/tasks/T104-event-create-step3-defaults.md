# T104 — Crear quedada: paso 3 con valores por defecto razonables

- **Estado:** propuesta — necesita OK de Yago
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

## Choque con decisiones previas (necesita OK de Yago)
Las reglas de qué hace falta para publicar vienen del brief (D-052, validación al publicar T57b) y de la guía de producto: nivel y terreno son parte de la promesa «sin miedo» (D-067). Quitarlos como obligatorios es cambiar el producto, no el pulido. **Alternativa compatible:** mantener los obligatorios pero con valor por defecto preseleccionado y editable, y marcar en rojo solo lo que falte; la regla del backend no cambia.

**No se programa hasta recibir el OK.**

## Alcance
### Frontend
- Valores por defecto «Todos los niveles» y «Mixto»; obligar solo a la distancia (o a nada).
- Los campos que falten se marcan en rojo al tocar «Publicar»; se quita el aviso «Falta: …» del pie si ya no aporta.
- Ritmo, plazas y «Nadie se queda atrás» se quedan como opcionales, sin ruido.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Una quedada se puede publicar con solo la distancia (si Yago confirma esa regla).
- [ ] Los valores por defecto no se muestran como «elegidos por la usuaria» en la ficha si no los tocó, o se muestran igual que los demás (decidir con Yago).
- [ ] Un campo obligatorio vacío se marca en rojo y se hace scroll hasta él.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 «Crear» y la guía de formularios.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `CreateEvent` y de la validación de publicación (backend T57b si cambia la regla).

## Notas y riesgos
Si la regla cambia en backend es una migración de reglas de validación, no de esquema.

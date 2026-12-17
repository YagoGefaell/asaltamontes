# T103 — Crear quedada: paso 1 más ligero, con la foto primero

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T57c, PR 430/434 (formularios guiados)
- **Rama sugerida:** `feat/T103-event-create-step1`
- **Cierra bugs:** —
- **Tamaño:** M
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que el paso 1 de la acción central del producto tenga pocas decisiones: foto, título y poco más, con «Siguiente» a la vista.

## Hallazgos que cubre
- **Q-4** — [02-quedadas.md](../ui-audit/02-quedadas.md) · ![crear-quedada-1](../ui-audit/img/crear-quedada-1.png)

## Alcance
### Frontend
- Paso 1 = **foto opcional** arriba + **título** + tipo (chips de 2-3 opciones con valor por defecto). Sin cambiar la estructura de 3 pasos ni el «Siguiente» fijo.
- **Organiza:** si solo hay una opción, no se muestra. Si hay varias (yo / comunidades de las que es capitana), **un solo `Input as="select"`** («Organiza: Yo / Trail Vigo») en lugar de 4 radios; DESIGN §4 permite el desplegable con 4 o más opciones y para 1+N comunidades se justifica.
- **Visibilidad** y «Ver más» salen del paso 1: pasan al paso 2 o al final del paso 3 bajo una sola fila «Más opciones» (valor por defecto visible en una línea, sin anunciar lo que se aprende usando).

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] El paso 1 se ve entero con «Siguiente» sin hacer scroll en 390×844 para una usuaria con 1 y con 3 comunidades.
- [ ] Para quien solo organiza como persona no aparece ningún selector de organizador.
- [ ] La visibilidad por defecto no cambia el comportamiento actual; solo cambia dónde se elige.
- [ ] Los borradores existentes siguen abriéndose con sus valores.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 «Crear» (formularios guiados) y la hoja «Crear quedada».. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `CreateEvent` (pasos, valores por defecto, organizador con 1 y N opciones, visibilidad movida).
- Sin cambios de backend: si la visibilidad cambia de paso, contrato intacto.

## Notas y riesgos
No tocar las reglas de publicación (T57b). Los tipos de quedada y la visibilidad por defecto salen de D-052/D-059; no se inventa ninguno. Texto de cada campo: una línea corta.

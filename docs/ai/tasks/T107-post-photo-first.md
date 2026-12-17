# T107 — Publicar: foto primero y «Publicar en» al final

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T107-post-photo-first`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que crear una publicación empiece por la foto, como el resto de creaciones guiadas, y sin select como primer campo.

## Hallazgos que cubre
- **P-1** — [09-publicar.md](../ui-audit/09-publicar.md) · ![publicar](../ui-audit/img/publicar.png)
- **P-2 (subtítulo de la hoja)** — [09-publicar.md](../ui-audit/09-publicar.md) · ![crear-hoja](../ui-audit/img/crear-hoja.png)

## Alcance
### Frontend
- `/posts/new`: zona de foto arriba (como «Crear comunidad»), texto debajo, sin etiqueta «Texto» (el placeholder basta).
- «Publicar en» pasa a una fila de una línea al final («Publicas en Mi perfil · Cambiar») que abre la lista de opciones; no es un `select` suelto como primer campo. Con una sola opción (solo perfil), no se muestra.
- Hoja «Crear»: subtítulo de Quedada «Organiza una salida».

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] La foto es lo primero que se ve en `/posts/new`.
- [ ] Con solo el perfil como destino no aparece «Publicar en».
- [ ] Publicar en una comunidad sigue funcionando y la publicación va a la comunidad elegida.
- [ ] Una sola acción principal: «Publicar» al final.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
«Crear comunidad» (foto primero) y DESIGN §4 formularios.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `CreatePost` (orden, destino por defecto, cambio de destino, sin opciones extra).

## Notas y riesgos
La fila «Cambiar» sigue el patrón de DESIGN para «elegir entre opciones» en Ajustes (fila con valor actual).

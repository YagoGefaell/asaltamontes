# T91 — Quedada patrocinada y ficha mínima de marca

- **Estado:** pendiente — **bloqueada por D11** (decisión pendiente; recomendación: solo administración)
- **Fase:** C · **Área:** marcas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** M1 (y lo mínimo de M6) · **Decisión:** D-028, T8, D11 pendiente
- **Depende de:** T79 (asistentes confirmadas), T34 (texto legal de publicidad), T69a (impresiones y clics)
- **Rama sugerida:** `feat/T91-sponsored-event`
- **Tamaño:** M (`security-reviewer`)

## Alcance
- Migración: `brands` (nombre, logo, descripción, enlace, categoría, activa) y `events.brand_id` + `brand_contribution` (texto: «prueba de material», «charla de fisio»…).
- Panel (solo administración, si se confirma D11): CRUD de marcas; categorías excluidas (alcohol, apuestas, tabaco/vapeo, adelgazantes, cirugía estética) no se pueden elegir; asociar una marca a una quedada oficial u ocurrencia.
- Ficha y tarjeta: «Quedada con [marca]» y etiqueta **«Publicidad»** siempre visible; ficha mínima de marca (logo, descripción, enlace, sus quedadas).
- Impresiones y clics como eventos de producto agregados (T69a), sin identificar a nadie ante la marca.

## Criterios de aceptación
- [ ] Toda quedada con marca lleva «Publicidad» en ficha, tarjeta, feed y vista previa.
- [ ] No se puede crear una marca de categoría excluida.
- [ ] Lo patrocinado no entra en la puntuación personalizada (T85).

## Tests requeridos
- IT del panel (permisos, categorías) y de los DTOs. Componentes. `/ui-review`.

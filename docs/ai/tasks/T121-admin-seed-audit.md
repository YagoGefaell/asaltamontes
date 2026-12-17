# T121 — Admin: usuaria de personal en el seed y auditoría visual

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T121-admin-seed-audit`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Cerrar el único hueco de la auditoría: el panel de administración no se revisó por no haber staff en el seed.

## Hallazgos que cubre
- **Admin** — [11-admin.md](../ui-audit/11-admin.md)

## Alcance
### Frontend
- Añadir una usuaria `staff` solo al perfil `seed` (nunca a producción) y repetir la auditoría de `/admin/*` a 390 px con capturas, registrando hallazgos como en `docs/ai/ui-audit/`.

### Backend / datos
Ver «Alcance» arriba: los cambios de servidor son los indicados.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] El perfil `seed` crea una usuaria de personal; el perfil de producción no.
- [ ] `docs/ai/ui-audit/11-admin.md` actualizado con capturas y hallazgos.

## Tests requeridos
- Test del seed (perfil `seed` crea staff, perfil por defecto no).

## Notas y riesgos
Prioridad baja: panel de uso interno.

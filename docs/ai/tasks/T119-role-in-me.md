# T119 — Exponer el rol de personal en /api/users/me y quitar el sondeo de moderación

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T119-role-in-me`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Dejar de generar un 403 por visita a Ajustes en el 99 % de las usuarias (`useIsStaff` sondea `/api/admin/reports?limit=1`).

## Hallazgos que cubre
- **S-3** — [08-ajustes.md](../ui-audit/08-ajustes.md)

## Alcance
### Frontend
- Backend: `UserMeDto` (o equivalente) incluye el rol/permiso de personal; se calcula con la autoridad ya existente, sin endpoints nuevos.
- Frontend: `useIsStaff` lee el valor de la sesión y se elimina la petición de sondeo.

### Backend / datos
Ver «Alcance» arriba: los cambios de servidor son los indicados.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Visitar Ajustes ya no genera peticiones a `/api/admin/*` para no-staff.
- [ ] El acceso a `/admin` y a las filas de moderación sigue igual para staff y bloqueado para el resto.
- [ ] Ninguna otra persona ve el rol de nadie (solo el propio).

## Tests requeridos
- Backend: test de `/api/users/me` con y sin rol.
- Front: test de `useIsStaff`.

## Notas y riesgos
Toca permisos: pasar `security-reviewer` y mencionar sus hallazgos en la PR. Extender, no sustituir la autenticación (D-012). No es una pieza de UI visible.

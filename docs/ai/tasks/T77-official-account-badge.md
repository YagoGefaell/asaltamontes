# T77 — Distintivo «Oficial Asaltamontes» para la cuenta de la asociación

- **Estado:** pendiente
- **Fase:** A · **Área:** seguridad · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P13 · **Decisión:** D-070
- **Depende de:** T75 (texto y componente del distintivo)
- **Rama sugerida:** `feat/T77-official-account`
- **Tamaño:** S (`security-reviewer`: lo pone solo la administración)

## Objetivo
Que la cuenta `@asaltamontesfemale` se reconozca y no se pueda suplantar con el mismo logo.

## Alcance
- Migración: `users.official_at timestamp NULL`.
- Panel: marcar y desmarcar una cuenta como oficial (solo ADMIN, `admin_audit_log`). Nunca desde la app.
- DTOs públicos de usuaria (perfil, autoría de publicaciones y comentarios, listas, organizadora de quedada): `official: boolean`.
- Front: el mismo distintivo junto al nombre donde aparezca.

## Criterios de aceptación
- [ ] Solo la administración marca una cuenta; queda auditado.
- [ ] El distintivo aparece en perfil, publicaciones, comentarios, búsqueda y quedadas.
- [ ] Una cuenta normal no puede ponérselo editando su perfil.

## Tests requeridos
- IT del endpoint (permisos, auditoría) y de los DTOs. Componentes. `/ui-review`.

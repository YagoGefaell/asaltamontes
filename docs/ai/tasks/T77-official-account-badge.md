# T77 — Cuenta verificada (✓) para la cuenta de la asociación

- **Estado:** pendiente (revisada con D-077 el 2026-12-07)
- **Fase:** A · **Área:** seguridad · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P13 · **Decisión:** D-070, leída con D-077: el distintivo es **el mismo ✓ de las comunidades verificadas**, sin el rótulo «Oficial Asaltamontes»
- **Depende de:** T75 (hecha). Reutiliza el componente del ✓ de comunidad
- **Rama sugerida:** `feat/T77-official-account`
- **Tamaño:** S (`security-reviewer`: lo pone solo la administración)

## Objetivo
Que la cuenta `@asaltamontesfemale` se reconozca y no se pueda suplantar con el mismo logo: lleva el ✓ junto a su nombre, como una comunidad verificada.

## Alcance
- Migración: `users.verified_at timestamp NULL` (mismo nombre de concepto que en comunidades).
- Panel: marcar y desmarcar una cuenta como verificada (solo ADMIN, `admin_audit_log`). Nunca desde la app.
- DTOs públicos de usuaria (perfil, autoría de publicaciones y comentarios, listas, organizadora de quedada): `verified: boolean`.
- Front: el mismo ✓ (y la misma etiqueta accesible, «Verificada») junto al nombre donde aparezca. Si Yago cambia el icono del ✓ (pendiente de D-077), cambia en los dos sitios.

## Fuera de alcance
- Rótulo «Oficial Asaltamontes» (D-077). Verificar cuentas que no sean la de la asociación: solo si Yago lo pide.

## Criterios de aceptación
- [ ] Solo la administración marca una cuenta; queda auditado.
- [ ] El ✓ aparece en perfil, publicaciones, comentarios, búsqueda y quedadas.
- [ ] Una cuenta normal no puede ponérselo editando su perfil.

## Tests requeridos
- IT del endpoint (permisos, auditoría) y de los DTOs. Componentes. `/ui-review`.

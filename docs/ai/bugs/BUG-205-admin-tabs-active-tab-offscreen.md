# BUG-205 — Panel de administración: la pestaña activa queda fuera de la vista

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-18, auditoría visual del panel (T121, `docs/ai/ui-audit/11-admin.md` A-1)

## Dónde
`frontend/src/app/StaffLayout.jsx` (8 secciones en `Tabs`) y `frontend/src/shared/ui/Tabs.jsx` (la fila se desplaza en horizontal, pero no lleva la pestaña activa a la vista).

## Qué pasa
A 390 px solo caben Estado, Métricas, Usuarias y Denuncias. En `/admin/feedback`, `/admin/verifications`, `/admin/invites` y `/admin/zones` la pestaña activa queda fuera de la pantalla: no se ve ninguna subrayada y no se sabe en qué sección se está. Pasa siempre al entrar por enlace directo o al recargar; al tocar una pestaña ya visible no.

## Cómo reproducir
1. Seed (`admin_demo` / `Montana-2026-admin`), ventana de 390 px.
2. Abrir `/admin/zones`.
3. La fila de pestañas muestra Estado…Denuncias, ninguna activa.

## Arreglo propuesto
En `Tabs`, al montar y al cambiar `value`, `scrollIntoView({ inline: "nearest", block: "nearest" })` sobre la pestaña activa (beneficia también a cualquier otra fila de pestañas que desborde). Test en `Tabs` que compruebe la llamada.

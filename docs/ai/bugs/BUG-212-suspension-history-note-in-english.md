# BUG-212 — El historial de suspensiones muestra «permanent» o «7 days»

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código (bug hunt de administración y moderación)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/admin/service/AdminReportService.java:226`, `frontend/src/pages/admin/AdminUserDetail.jsx:120`, `:197`

## Qué pasa
La nota de auditoría guarda la duración en inglés (`permanent`, `7 days`) y la ficha de usuaria la pinta tal cual: «Suspendida · 1 nov 2026 permanent».

## Cómo reproducir
Suspender una cuenta desde su ficha y mirar «Suspensiones».

## Arreglo propuesto
Traducir el prefijo al pintar (`permanent` → «Permanente», `N days` → «N días»); así valen también las entradas ya guardadas.

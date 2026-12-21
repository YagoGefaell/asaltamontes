# BUG-213 — Panel de feedback: al cambiar de pestaña quedan los comentarios y el cursor de la anterior

- **Estado:** resuelto (PR `fix/BUG-213-feedback-tab-state`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código y test temporal (bug hunt de administración y moderación)

## Dónde
`frontend/src/features/admin/hooks/useAdminFeedback.js:15`, `:33`

## Qué pasa
Al cambiar de filtro no se vacían `items`, `hasMore` ni el cursor. Mientras carga se ven los de la pestaña anterior bajo la nueva y, si la petición falla, se quedan ahí; «Cargar más» pide entonces la nueva pestaña con el cursor de la vieja y añade el resultado a la lista vieja. Denuncias lo evita remontando con `key`.

## Cómo reproducir
En «Nuevos» con más de una página, cortar la red y pasar a «Vistos»; recuperar la red y pulsar «Cargar más». Reproducido con un test temporal.

## Arreglo propuesto
Montar la lista con `key={status}`, como `ReportQueue` en `AdminReports.jsx`.

# BUG-210 — Denunciar algo ya descartado dice «Lo revisaremos»

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/reports
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código y test temporal (bug hunt de administración y moderación)

## Dónde
`frontend/src/features/reports/components/ReportForm.jsx:10`, `backend/src/main/java/io/github/yagogefaell/asaltamontes/report/service/ReportService.java:64`

## Qué pasa
El backend da 409 «Ya revisamos tu denuncia sobre esto y no encontramos motivo para actuar» durante los 7 días tras un descarte. El formulario cambia cualquier 409 por «Ya has denunciado esto. Lo revisaremos.»: la usuaria cree que hay una denuncia en revisión y no se ha guardado nada.

## Cómo reproducir
Denunciar una publicación, descartarla desde el panel y volver a denunciarla. Reproducido con un test temporal del formulario.

## Arreglo propuesto
En el 409 mostrar `error.message` (ambos mensajes del backend son válidos).

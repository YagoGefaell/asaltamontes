# BUG-211 — La denuncia de una comunidad muestra un uuid en vez de la comunidad

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código (bug hunt de administración y moderación)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/admin/service/AdminReportService.java:299`, `frontend/src/pages/admin/AdminReportDetail.jsx:132`

## Qué pasa
Para todo lo que no es `USER`, `target` es el uuid público. La ficha lo pinta en «Comunidad», así que se lee un uuid. Las acciones del panel sobre comunidades (renombrar, capitanas, fusionar, retirar sello) piden el identificador (slug), que desde la denuncia no se ve; la copia del texto se borra además a los 30 días de resolverla.

## Cómo reproducir
Denunciar una comunidad y abrir la denuncia en el panel. Verificar con un test de integración del detalle con `targetType=COMMUNITY`.

## Arreglo propuesto
Para `COMMUNITY`, devolver el slug en `target` (como el `username` en `USER`).

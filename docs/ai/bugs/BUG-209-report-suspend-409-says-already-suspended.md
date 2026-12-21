# BUG-209 — Suspender desde una denuncia ya resuelta dice «Esta cuenta ya está suspendida»

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código y test temporal (bug hunt de administración y moderación)

## Dónde
`frontend/src/pages/admin/AdminReportDetail.jsx:96`

## Qué pasa
`suspend-user` responde 409 en dos casos: la cuenta ya está suspendida o la denuncia ya está resuelta («Esta denuncia ya está resuelta», `claim`). La pantalla muestra «Esta cuenta ya está suspendida.» en los dos. Si otra moderadora descartó la denuncia, quien intenta suspender cree que la cuenta está suspendida cuando no lo está.

## Cómo reproducir
Abrir la misma denuncia en dos sesiones, descartarla en una y suspender en la otra. Reproducido con un test temporal de la pantalla (mock con el 409 de `claim`).

## Arreglo propuesto
Mostrar `err.message` en el 409 (el backend ya distingue los dos casos en español).

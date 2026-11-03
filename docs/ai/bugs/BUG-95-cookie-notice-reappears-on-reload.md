# BUG-95 — El aviso de cookies vuelve a salir al recargar aunque se pulse «Entendido»

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/legal
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-03, Yago

## Dónde
`frontend/src/main.jsx:18` → `frontend/src/utils/helpers.js` (`storage.clearAppData`)

## Qué pasa
Al arrancar, la app llama a `storage.clearAppData()`, que borra del `localStorage` toda clave que contenga «asaltamontes», «auth» o «user». El aviso guarda la decisión en `asaltamontes.cookieNoticeSeen`, así que cada recarga la borra y el aviso vuelve a salir.

## Cómo reproducir
Abrir `/login`, pulsar «Entendido» y recargar: el aviso aparece de nuevo. Test: `LegalPage.test.jsx`, «stays closed after a reload…».

## Arreglo propuesto
Lista `DEVICE_KEYS` en `helpers.js` con las decisiones del dispositivo que no son datos de la usuaria; `clearAppData` no las borra ni al arrancar ni al cerrar sesión. El resto de la limpieza no cambia.

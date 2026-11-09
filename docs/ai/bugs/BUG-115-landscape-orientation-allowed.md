# BUG-115 — La app se puede girar a horizontal en el móvil

- **Estado:** resuelto (PR `fix/BUG-115-portrait-only`)
- **Severidad:** baja
- **Confianza:** confirmada
- **Área:** frontend/pwa
- **Tarea que lo resuelve:** ninguna
- **Detectado:** 2026-11-09, Yago con el móvil: «puedo poner en horizontal la pantalla y no debería, está pensado para ser vertical».

## Qué pasa
`manifest.webmanifest` ya declara `"orientation": "portrait"`, pero solo lo respetan las PWA instaladas en Android. En el navegador y en iOS la pantalla gira y el diseño (pensado para vertical) se rompe.

## Arreglo
Un aviso a pantalla completa «Gira el móvil» (`RotateNotice`) que el CSS muestra solo en horizontal, con puntero táctil y altura ≤ 500 px (no afecta a escritorio ni a tabletas). No se puede bloquear la orientación por API fuera de pantalla completa.

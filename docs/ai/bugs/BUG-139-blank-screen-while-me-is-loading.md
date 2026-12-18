# BUG-139 — Pantalla en blanco sin límite mientras `/api/users/me` no responde

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/auth
- **Tarea que lo resuelve:** PR `fix/auth-front-138-140`
- **Detectado:** 2026-11-17, `security-reviewer` sobre T45b

## Dónde
`frontend/src/app/guards/AuthGuard.jsx` (`return null` mientras `appDataPaused`).

## Qué pasa
Desde T45b `AuthGuard` no monta ninguna pantalla privada hasta saber el tipo de cuenta. Si `/me` tarda o se cuelga, una persona ve la pantalla en blanco sin esqueleto ni tiempo límite (antes la app se pintaba sin esperar a `/me`). Cuesta un viaje de red más tras cada carga.

## Arreglo propuesto
Un esqueleto de carga (o `Loading`) en lugar de `null` y un tiempo límite que pase a «Reintentar». Valorar guardar `accountType` en la sesión para no esperar a `/me` tras cada recarga.

# BUG-140 — Entrar sin sesión a una ruta privada pierde el destino tras iniciar sesión

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/auth
- **Tarea que lo resuelve:** PR `fix/auth-front-138-140`
- **Detectado:** 2026-11-17, T42c

## Dónde
`frontend/src/app/guards/AuthGuard.jsx` y `PublicOnlyGuard.jsx`.

## Qué pasa
`AuthGuard` manda a `/access` sin recordar la ruta pedida, y `PublicOnlyGuard` lleva siempre a `/home` después de iniciar sesión. Quien toca un aviso push (`/messages?conversation=<uuid>`) con la sesión caducada (la cookie de refresco dura 7 días) acaba en Inicio, no en el chat. Lo mismo con cualquier enlace profundo (quedada compartida, aviso por correo) abierto sin sesión.

## Cómo reproducir
Con la sesión caducada, abrir `/messages?conversation=<uuid>`: tras iniciar sesión se llega a `/home`.

## Arreglo propuesto
`AuthGuard` navega a `/access` con `state={{ from: location }}` y el flujo de acceso, al autenticarse, vuelve a `from` si es una ruta propia (misma validación que `isSafeAppPath` de `features/push/webPush.js`: empieza por `/`, no por `//`).

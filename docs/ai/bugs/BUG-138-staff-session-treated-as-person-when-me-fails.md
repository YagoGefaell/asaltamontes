# BUG-138 — Si `GET /api/users/me` falla al entrar, la cuenta STAFF se trata como una persona

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/auth
- **Tarea que lo resuelve:** PR `fix/auth-front-138-140`
- **Detectado:** 2026-11-17, `security-reviewer` sobre T45b

## Dónde
`frontend/src/features/auth/hooks/AuthProvider.jsx` (`loadCurrentUser`, el `finally` que marca `accountResolved`).

## Qué pasa
Si `/api/users/me` falla (red, 5xx) tras el login de la cuenta STAFF, se marca la cuenta como resuelta sin `currentUser`: se monta la app de persona, se abre STOMP y se piden notificaciones y chats, que acaban en 403 (el backend manda, no hay fuga de datos). El efecto no reintenta `/me` hasta recargar. Es un caso raro (`/me` es lo primero que se pide); lo elegido en T45b es no dejar la app bloqueada para las personas.

## Arreglo propuesto
Reintentar `/me` con backoff mientras no haya `currentUser`, o mantener `appDataPaused` con una pantalla «Reintentar» en lugar de abrir la app.

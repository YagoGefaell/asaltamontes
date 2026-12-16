# BUG-175 — Cualquiera puede bloquear el login de otra usuaria gastando su cubo `login:user:<username>`

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/infrastructure
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, bug hunt de ratelimit (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/AuthRateLimitFilter.java:67-71`

## Qué pasa
La clave `login:user:<username>` la controla quien llama (el `username` del cuerpo, sin autenticar) y el contador se incrementa **antes** de comprobar la contraseña y con cada intento, también con el correcto. Con 5 peticiones por minuto desde una sola IP con `{"username":"victima",...}` la víctima recibe 429 en sus propios logins de forma indefinida (un intento cada ~12 s basta para mantenerlo). Es denegación de servicio dirigida contra cuentas concretas (p. ej. admins o moderadoras, cuyos usernames son públicos). `/auth/refresh` no se ve afectado, así que solo impide nuevos inicios de sesión.

## Cómo reproducir
Desde la IP A: 5 `POST /auth/login` con `username=victima` y contraseña falsa. Desde la IP B: login correcto de `victima` → 429 con `Retry-After`.

## Arreglo propuesto
Mantener el límite por IP como protección principal. Para el de usuaria: contar solo los **fallos** (incrementar tras el 401), o clave `(username, IP/64)` más un tope global por usuaria bastante mayor, o retardo progresivo en lugar de bloqueo. Propuesta dentro del diseño actual (D-012), sin sustituirlo.

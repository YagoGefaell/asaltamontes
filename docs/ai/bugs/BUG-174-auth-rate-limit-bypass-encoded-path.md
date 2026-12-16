# BUG-174 — El limitador de /auth/* se salta con una ruta codificada (`/auth/%6cogin`)

- **Estado:** resuelto
- **Severidad:** alta
- **Confianza:** probable
- **Área:** backend/infrastructure
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, bug hunt de ratelimit (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/AuthRateLimitFilter.java:58-60` (`shouldNotFilter`), `:62-90` (`switch`) y `:106-108` (`pathOf`)

## Qué pasa
`pathOf` usa `request.getRequestURI()`, que **no está decodificado ni normalizado**. El `switch` compara con literales exactos. nginx reenvía la URI tal cual (`proxy_pass` sin URI en `location /auth/`). Spring MVC sí decodifica los segmentos al enrutar, y `StrictHttpFirewall` solo rechaza `%2e %2f %5c %25 %3b`, no `%6c`. Una petición `POST /auth/%6cogin` (o `/auth/log%69n`, `/auth/regist%65r`...) cae en `default -> retryAfter = 0`, llega a `AuthController.login` y **no cuenta para ningún límite** (ni IP ni usuaria): fuerza bruta de contraseñas, creación masiva de cuentas y abuso de `forgot-password` / `verify-email` sin tope. Mismo efecto con cualquier variante que MVC acepte pero el `switch` no (p. ej. `;` si se relajara el firewall).

## Cómo reproducir
Con el limitador activo, enviar 20 `POST /auth/%6cogin` con credenciales erróneas desde la misma IP: ninguna recibe 429 (con `/auth/login` la 6.ª sí). Verificar antes que MVC enruta la ruta codificada (test MockMvc/IT en `RateLimitIT`).

## Arreglo propuesto
Decidir la ruta con la misma lógica que MVC: `UrlPathHelper`/`ServletRequestPathUtils` (decodificada, sin `;`) o `PathPatternRequestMatcher`, y `default` **restrictivo** para cualquier `POST /auth/**` no reconocido (o rechazar con 400 las URIs que contengan `%` en `/auth/`). Test con rutas codificadas. No cambia el modelo de auth (D-012).

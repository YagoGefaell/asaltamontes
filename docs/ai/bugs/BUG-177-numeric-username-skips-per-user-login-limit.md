# BUG-177 — Un `username` no textual en el JSON de login se salta el límite por usuaria

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/infrastructure
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, agrupable con BUG-174)
- **Detectado:** 2026-12-15, bug hunt de ratelimit (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/AuthRateLimitFilter.java:115-120` (`usernameOf`)

## Qué pasa
`usernameOf` devuelve `null` si el campo no es textual (`username.isTextual()`) y entonces no se aplica `login:user:...`. Pero Jackson, al deserializar `LoginRequest(String username, ...)`, **coerciona números y booleanos a String** por defecto: `{"username":123456,"password":"x"}` pasa el filtro sin cubo por usuaria y el controlador lo autentica como `"123456"`. Si hay usernames solo numéricos (comprobar el patrón de registro), el límite por usuaria no protege esas cuentas y solo queda el de IP (rotable, ver BUG-178). Lo mismo con cuerpo > 4096 B es inocuo (el controlador recibe el cuerpo truncado y devuelve 400).

## Cómo reproducir
Verificar si el patrón de username admite solo dígitos; después 20 logins con `"username":<número>` desde la misma IP rotando... o con IP fija tras agotar solo el cubo de IP: el cubo de usuaria nunca se consulta.

## Arreglo propuesto
Usar `username.asText()` para nodos escalares (`isValueNode()`), o `ObjectMapper.readValue(body, LoginRequest.class)` con la misma configuración que el controlador, y tratar "no se pudo extraer" como clave genérica de IP, no como "sin límite".

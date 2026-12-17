# BUG-200 — Un username «search», «following» o «followers» hace inaccesible su perfil y las rutas devuelven una lista

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; el patrón de username los permite y solo se reserva el de STAFF)
- **Área:** backend/user
- **Tarea que lo resuelve:** PR `fix/BUG-197-198-200-profile-session-usernames`
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
- `backend/.../user/controller/UserController.java:81,94` (`GET /api/users/search`, `GET {username}`) y `UserFollowController.java:80,97` (`/following`, `/followers`): las rutas literales ganan a `{username}`.
- `backend/.../user/service/UserValidator.java:123-139` y `admin/staff/ReservedUsernames.java`: solo se reserva el username de la cuenta STAFF.
- `UserFieldRules.USERNAME_PATTERN` admite `search`, `following`, `followers`.

## Qué pasa
Quien se registre (o renombre) como `search`, `following` o `followers` tiene un perfil al que nadie llega: `GET /api/users/search`, `/following` y `/followers` devuelven listas en lugar de su perfil (la pantalla de perfil recibe una página en vez de un perfil). `me` no cumple el mínimo de 3 caracteres; quedan `search`, `following` y `followers`.

## Cómo reproducir
Registrar la usuaria `search`, y como otra usuaria pedir `GET /api/users/search`: devuelve una página de resultados, no el perfil. Test: registrar cada nombre y esperar 409 «Username ya registrado».

## Arreglo propuesto
Ampliar `ReservedUsernames` con los segmentos literales de `/api/users/**` y aplicarlos en `validateUsername`. Migración de datos si ya existe alguna cuenta con esos nombres (comprobar en la BD de la demo).

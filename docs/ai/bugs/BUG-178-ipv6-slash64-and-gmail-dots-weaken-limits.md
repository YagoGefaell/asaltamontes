# BUG-178 — Los límites por IP/dirección se diluyen: rotación de /64 IPv6 y alias de Gmail con puntos

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/infrastructure
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, bug hunt de ratelimit (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/ClientIp.java:30-41`; `backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/UserActionLimiter.java:137` (normalización de `mail-to:`)

## Qué pasa
1. La clave IPv6 es el /64. Quien dispone de un /48 (habitual en hosting y algunos ISP; 65 536 /64) o de un /56 obtiene miles de cubos distintos: login, registro y `forgot-password` por IP quedan sin efecto práctico (y llenan el mapa, BUG-176). Un /64 por usuaria doméstica es correcto, pero no hay tope agregado por prefijo mayor.
2. `mayEmail` solo normaliza `+tag`. `v.ictima@gmail.com`, `vi.ctima@gmail.com`... son el mismo buzón de Gmail pero cuentan como direcciones distintas (3/h y 6/día cada una): el tope "no inundar a un tercero" (BUG-084) se esquiva con variantes de puntos; solo lo frena `emailsPerIpPerDay` (20/día por /64, que sufre el punto 1) y el global.

## Cómo reproducir
1. Peticiones desde `2001:db8:aaaa:N::1` cambiando N: ningún 429. 2. Registrar 6 cuentas con variantes con puntos del mismo Gmail: los 6 correos se envían.

## Arreglo propuesto
Añadir un cubo agregado por /48 (más holgado) además del /64; para correo, normalizar puntos en `gmail.com`/`googlemail.com` al construir la clave. Aceptar el residuo como riesgo documentado si se prefiere simplicidad.

## Resolución
- IPv6: cada límite por IP de `/auth/*` y el tope diario de correos por IP tienen además un cubo por /48 con el límite × `asaltamontes.rate-limit.ipv6-slash48-factor` (16 por defecto: 80 logins/min y 320 correos/día por /48; holgado porque las operadoras móviles reparten /64 de una misma /48 entre muchas abonadas, y cada /64 sigue con su límite propio). El /48 solo lo gastan las peticiones que el /64 deja pasar. IPv4 no cambia.
- Correo: la clave del buzón (topes por dirección y «olvidé mi contraseña») quita los puntos de la parte local en `gmail.com`/`googlemail.com` y trata `googlemail.com` como `gmail.com`, además del `+tag`.
- Riesgo residual aceptado: quien tenga varios /48 o un /32 sigue repartiendo intentos; lo frenan el límite por username (BUG-175) y el tope global de correos.

# BUG-176 — El mapa del RateLimiter no tiene cota dura y se llena con claves que controla el cliente

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/infrastructure
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; relacionado con BUG-167, que trata solo del coste de la limpieza)
- **Detectado:** 2026-12-15, bug hunt de ratelimit (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/RateLimiter.java:14-45`; claves en `AuthRateLimitFilter.java:67-71`, `UserActionLimiter.java:101-103` (`password-reset:key:<email>`, ventana 1 h) y `:134-146` (`mail-to:<address>:h/:d`, ventanas de 1 h y 1 día), `ProductEventWriter.java:71` (`product-events:once:<dedupeKey>`)

## Qué pasa
`windows` es un `ConcurrentHashMap` sin tamaño máximo. La limpieza solo elimina ventanas **ya caducadas**; con ventanas de hora/día y claves nuevas en cada petición, nada se libera y el heap crece sin tope. Las claves incluyen texto del cliente: `username` (hasta 4096 B de cuerpo, `usernameOf` no limita la longitud a los 100 de `LoginRequest`), el email de `forgot-password` (cualquier cadena válida; se cuenta antes de saber si existe) y las direcciones destino de `mayEmail`. Cada IP aporta ~5 claves/min de cada tipo (los límites por IP no impiden crearlas) y, al rotar IPv6 /64 o usar botnets, no hay límite global. En el servidor de casa es un vector de OOM / GC thrash para toda la app.

## Cómo reproducir
Test unitario: 1 000 000 `tryAcquire("k"+i, 1, Duration.ofDays(1))` y comprobar `windows.size()` (crece hasta 1 000 000, nunca baja). O repetir `POST /auth/forgot-password` con emails distintos desde varias IPs y observar el heap.

## Arreglo propuesto
Sustituir por una caché acotada con expiración (Caffeine `maximumSize` + `expireAfterWrite`, ya propuesta en BUG-167), con un tope por prefijo de clave para que una familia de claves no expulse a las demás; recortar la longitud del `username` y del email antes de usarlos como clave (p. ej. hash o `substring(0,100)`).

## Resolución
Sin dependencia nueva (Caffeine descartado para no tocar el `pom`): el `RateLimiter` lleva la cuenta de ventanas por familia de clave (texto antes del segundo `:`) con un tope de 10 000 por familia y 200 000 en total. Una clave nueva por encima del tope no se cuenta (falla abierto; el resto de límites de la petición sigue aplicando) y fuerza un barrido de las caducadas en cuanto toque. Las claves de más de 200 caracteres se guardan como `familia:#sha256`. Las claves `mail-to:` y `mail-ip:` pasan a `mail-to:h:<buzón>`, `mail-to:d:<buzón>` y `mail-ip:key:<ip>` para seguir la convención.

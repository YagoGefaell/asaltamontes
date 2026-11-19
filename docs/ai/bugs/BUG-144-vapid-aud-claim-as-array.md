# BUG-144 — Ningún aviso push llega: el JWT de VAPID manda `aud` como lista

- **Estado:** resuelto (PR `fix/BUG-144-vapid-aud-array`; falta la prueba de Yago en el iPhone tras desplegar)
- **Severidad:** crítica (el push no funciona en ningún dispositivo ni navegador)
- **Confianza:** confirmado (reproducido en local con Chrome y FCM reales)
- **Área:** backend/push
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia). Era la causa que buscaba T49c
- **Detectado:** 2026-11-19, prueba local de extremo a extremo con el aviso de prueba de T49c1

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/push/sender/WebPushSender.java`, `vapidToken()`.

## Qué pasa
El JWT de VAPID se firmaba con `Jwts.builder().audience().add(audience).and()`. En jjwt 0.12+ `add` escribe la reclamación como **lista**: `"aud":["https://fcm.googleapis.com"]`. RFC 8292 exige una **cadena**. Los servicios de avisos rechazan el envío con 403:
- FCM (Chrome, Android): `permission denied: invalid aud claim`.
- Apple (`web.push.apple.com`, iPhone): no probado en un iPhone, porque hace falta HTTPS, pero rechaza igual los JWT que no cumplen (`BadJwtToken`).

Ningún aviso salía del servidor. Lo demás estaba bien: el registro del dispositivo, el cifrado RFC 8291 y el service worker.

Los tests no lo detectaban porque validaban el JWT con el parser de jjwt, que acepta `aud` como cadena y como lista.

## Cómo reproducir
1. Stack `-dev` con claves VAPID.
2. En Chrome, suscribir el navegador y registrar el dispositivo.
3. `POST /api/push/devices/{publicId}/test` → `{"result":"FAILED","status":403,"reason":"permission denied: invalid aud claim"}`.

Con el arreglo: `DELIVERED 201`, y el service worker muestra «Aviso de prueba».

## Arreglo
- `audience().single(audience)`, que escribe `aud` como cadena.
- `WebPushSenderTest` lee el JSON crudo del JWT y comprueba que `aud` es una cadena. Sin el arreglo, falla.

# BUG-97 — Código de depuración de cookies muerto (`utils/cookies.js`, `_logCookieDetails`)

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/auth
- **Tarea que lo resuelve:** ninguna (PR `fix/` o `refactor/` propia)
- **Detectado:** 2026-11-03, revisión del almacenamiento del navegador (tras BUG-95/96)

## Dónde
- `frontend/src/utils/cookies.js`: nadie lo importa.
- `frontend/src/lib/api-client.js` `_logCookieDetails`: nadie lo llama.

## Qué pasa
Son utilidades de depuración que vuelcan `document.cookie` y `localStorage` en la consola, con emojis y `console.log`. Hoy no se ejecutan, pero si alguien las vuelve a llamar sacarían a la consola lo que haya en las cookies legibles. Además, contradicen la Definition of Done (sin `console.log` de depuración) y despistan al leer el código de autenticación. La cookie de refresh es `HttpOnly`, así que no se filtra.

## Cómo reproducir
`grep -rn "utils/cookies\|_logCookieDetails" frontend/src`: solo aparecen sus definiciones.

## Arreglo propuesto
Borrar `utils/cookies.js` y el método `_logCookieDetails`. Toca `api-client.js` (código de Yago, D-012): es solo quitar código sin uso; confirmarlo con Yago en la PR.

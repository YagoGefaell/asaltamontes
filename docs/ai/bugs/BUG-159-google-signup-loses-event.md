# BUG-159 — Crear la cuenta con Google desde una quedada compartida lleva a Inicio, no a la quedada

- **Estado:** resuelto (PR fix/BUG-159-google-return-to-event)
- **Severidad:** baja
- **Confianza:** confirmado (test)
- **Área:** frontend/auth
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia); limitación anotada en T60b (#427)
- **Detectado:** 2026-12-04, revisión de T60b

## Dónde
`features/auth/hooks/useGoogleEntry.js` y `pages/access/RegisterFromGoogle.jsx`.

## Qué pasa
Desde `/quedada/:id`, «Ya tengo cuenta» o «Voy» llevan a login/registro con `state.from`. Una cuenta de Google que ya existe vuelve a la quedada (el guard lee ese state). Un email nuevo va a `/register` con el alta pendiente, pero sin `from`, y al terminar `RegisterFromGoogle` navega a `/home`.

## Arreglo
`useGoogleEntry` pasa la quedada (validada con `returnTo`) junto al alta pendiente, y `RegisterFromGoogle` termina en `returnTo(state)`. También la conserva si el token caduca y vuelve al registro normal.

# BUG-102 — Fuera del perfil, el botón de seguir dice «Siguiendo» cuando en realidad se ha solicitado

- **Estado:** resuelto (PR `fix/BUG-102-follow-requested-state`)
- **Severidad:** media
- **Confianza:** confirmado (Yago, 2026-11-05)
- **Área:** frontend/users · backend/user
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-05, Yago al probar la app

## Dónde
`frontend/src/shared/components/FollowUserButton.jsx` (Inicio, Buscar, seguidoras y seguidas, notificaciones) y las listas de personas de la API (`UserSearchDto`, `ActorDto`).

## Qué pasa
El perfil usa `ProfileFollowButton`, que tiene tres estados: Seguir o Solicitar, Solicitado y Siguiendo. Las listas usaban `FollowUserButton`, que solo tiene dos:
- **Al pulsar:** pasa a «Siguiendo» sin mirar la respuesta del servidor. Con un perfil privado, el servidor responde `REQUESTED`, pero el botón no lo tiene en cuenta.
- **Contador:** suma uno a «siguiendo» aunque solo se haya enviado una solicitud.
- **Datos que faltan:** las listas no decían si el perfil es privado ni si ya hay una solicitud pendiente, así que el botón tampoco podía empezar en «Solicitar» o «Solicitado».

## Arreglo
- **API:** `UserSearchDto` (búsqueda, seguidoras, seguidas y recomendaciones) gana `isFollowRequested` e `isPrivate`. `ActorDto` (notificaciones) gana `followRequestedByMe` y `privateProfile`.
- **Frontend:** `FollowUserButton` pasa a usar `ProfileFollowButton`, con los mismos tres estados en toda la app. El estado lo decide la respuesta del servidor.
- **Comunidades privadas (pregunta de Yago en #239):** la búsqueda de comunidades (`CommunitySearchDto`) gana `joinRequested`, y la fila de Comunidades se lo pasa a `CommunityRequestButton`. Así, al recargar sigue saliendo «Solicitud enviada» en vez de «Solicitar unirse». Las recomendadas de Inicio solo son públicas (T32a), así que ahí no pasa.

# T36 — Caché de datos compartida y sincronización entre pantallas

- **Estado:** en curso. **T36a hecha** (PR `refactor/T36a-query-client`): `@tanstack/react-query` 5.104.5, `lib/query/` (cliente, claves, mapa de invalidaciones con test, vaciado al cerrar sesión), perfil propio y ajeno en caché, seguir invalida. T36e cubierta por `perf/T36x-image-cache`. Pendiente aparte (toca la autenticación, D-012): `AuthProvider` pide `/api/users/me` por su cuenta al cargar; unificarlo con la caché necesita el OK de Yago
- **Fase:** pulido de la demo (antes de invitar a las corredoras)
- **Depende de:** —
- **Rama sugerida:** `refactor/T36a-query-client`, `refactor/T36b-…` (una por sub-PR)
- **Cierra bugs:** —
- **Tamaño:** L → sub-PRs

## Objetivo
Que lo que hace una usuaria se vea **en toda la app al momento**, y que **navegar no repita peticiones** que ya se hicieron hace un momento. Hoy no pasa ninguna de las dos cosas:
- Si sigues a alguien, el perfil no lo refleja. Si publicas, tu perfil no muestra la publicación nueva.
- Al volver a una pantalla se vuelven a pedir tu perfil, el feed y las imágenes.

Decisión: **D-031** (TanStack Query, usado con criterio).

## Contexto (`main` a 2026-11-04)
- Sin capa de datos compartida: cada página llama a su `service` en un `useEffect` y guarda el resultado en su estado. Al desmontarse, lo pierde.
- Contextos propios: `UserProfileContext` (perfil propio), `ConversationsContext` (chats, con WebSocket) y `NotificationsContext`. Cada uno se actualiza por su lado.
- Imágenes privadas de publicaciones: la URL firmada es estable durante una ventana (`MediaUrlSigner`: caducidad redondeada a la ventana), y nginx las sirve con `Cache-Control: private, max-age=3600` (era 300; Yago, 2026-11-05, PR `perf/T36x-image-cache`). En el feed, la foto usa `srcset` (640/1280) para que cada móvil baje el tamaño que necesita.

## Principios (D-031)
1. **La caché no puede esconder contenido nuevo.** Lo que cambia a menudo se vuelve a pedir siempre al entrar en la pantalla (feed, notificaciones, lista de chats, detalle de quedada con plazas). Mientras llega la respuesta, se muestra lo que ya había, sin pantalla en blanco ni *skeleton*.
2. **Lo que cambia poco** (tu perfil, ciudades, textos legales, ajustes) se reutiliza sin pedirlo otra vez durante unos minutos, salvo que una acción lo invalide.
3. **Cada acción invalida o actualiza todo lo que toca**, con un mapa explícito y con test. Por ejemplo:
   - seguir → contadores de los dos perfiles, botón en listas y sugerencias;
   - publicar → feed y muro del perfil o de la comunidad;
   - unirse a una comunidad → mis comunidades, el perfil de la comunidad y las sugerencias;
   - apuntarse a una quedada → su detalle, mis quedadas y la lista.
4. **El WebSocket escribe en la caché** (mensaje nuevo, notificación nueva) en vez de pedir la lista otra vez.
5. **Actualización optimista** solo en lo reversible y con vuelta atrás si falla: like, seguir, apuntarse.
6. Al volver a la app (`refetchOnWindowFocus`) y al reconectar, se refresca lo que tenga más de N segundos.

## Sub-PRs
| Sub-PR | Qué |
|---|---|
| **T36a** | `@tanstack/react-query` (versión fija), `QueryClientProvider` en `providers.jsx`, valores por defecto (reintento 1, `staleTime` por tipo, `refetchOnWindowFocus`), `queryKeys.js` con la convención de claves y **el mapa de invalidaciones** como módulo con test. Migra el perfil propio y los perfiles ajenos, más seguir y dejar de seguir. Medición «antes/después» del número de peticiones en un recorrido fijo (script Playwright del scratchpad, cifras en la PR) |
| **T36b** | Publicaciones: feed, muros (perfil y comunidad) y detalle con `useInfiniteQuery`. Publicar, borrar, like y comentar actualizan todas las vistas |
| **T36c** | Comunidades y quedadas: listas, detalles, mis comunidades y mis quedadas. Unirse, salir, apuntarse y desapuntarse, con sus contadores |
| **T36d** | Notificaciones y lista de chats: el WebSocket escribe en la caché. Los contextos actuales se adelgazan o desaparecen si ya no aportan nada |
| **T36e** | Imágenes: `Cache-Control` de `/media/post-image/` alineado con la ventana de la firma (`private`, `max-age` = lo que le queda a la URL, como mucho la ventana), sin servir nada caducado. Avatares y portadas públicas ya van con `immutable` |

## Criterios de aceptación
- [ ] Seguir o dejar de seguir, publicar o borrar, unirse o salir y apuntarse o desapuntarse se ven en **todas** las pantallas afectadas sin recargar (un test por acción del mapa de invalidaciones).
- [ ] En el recorrido medido (Inicio → Perfil → Inicio → Comunidades → Inicio), las peticiones repetidas a `/api/users/me` y al feed bajan a las imprescindibles. Las cifras van en la PR.
- [ ] El feed, las notificaciones y los chats siguen mostrando lo nuevo al entrar y al volver a la app.
- [ ] Cerrar sesión borra toda la caché (`queryClient.clear()`): nada de la usuaria anterior queda visible.

## Fuera de alcance
- Modo sin conexión o caché persistente en disco (la PWA no es *offline*, T26).
- El historial de mensajes de cada chat (sigue en su provider; se revisa en T36d solo si simplifica).

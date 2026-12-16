# BUG-180 — «Cargar más» de las solicitudes de unión falla (400) tras decidir la última fila cargada, y la lista entera desaparece

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** backend/community + frontend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, bug-hunt de `community` (lectura de código)

## Dónde
- `community/service/CommunityModerationService.java` (`requests`: `joinRequestRepository.findByPublicIdAndCommunityId(...)` y `page`, `orElseThrow(() -> new BadRequestException("Cursor no válido"))`)
- `frontend/src/pages/communities/settings/PersonRequestList.jsx` (`useRowAction` / `ListShell`) y `frontend/src/features/communities/hooks/useCursorList.js` (`loadMore`)

## Qué pasa
El cursor del listado de solicitudes es el `publicId` de la última solicitud de la página, y el servidor saca la posición **de esa fila**. Decidir una solicitud (aceptar o rechazar) la **borra** (`deleteRequest`), así que la fila del cursor deja de existir. La moderadora trabaja la lista de arriba abajo y, al llegar a la fila 20 (la que da el cursor), la acepta; la UI la quita del estado (`removeItem`) pero conserva `nextBefore`. Si pulsa «Cargar más», `GET /requests?before=…` devuelve 400 «Cursor no válido».

Peor: `useCursorList.loadMore` guarda el error en `error` y `ListShell` comprueba `list.error` antes que los items, así que desaparece la lista entera (también las solicitudes ya cargadas) y se ve solo el error. En las listas de expulsadas y del registro no pasa porque sus filas (entradas del log) no se borran.

## Cómo reproducir
Comunidad privada con más de 20 solicitudes pendientes. Abrir Solicitudes, aceptar la 20.ª y pulsar «Cargar más»: 400 y lista vacía con error. Test de backend: pedir página 1, rechazar la última fila y pedir `before` con su cursor.

## Arreglo propuesto
Backend: el cursor de solicitudes debe llevar la posición (`created_at` y `public_id`) en el propio token, que ya la codifica (`OpaqueCursor.order()`), y usarla sin buscar la fila; mantener el 400 solo para tokens mal formados. Frontend (complementario): que un error de `loadMore` no oculte los items ya cargados (mostrar el error junto a «Cargar más»).

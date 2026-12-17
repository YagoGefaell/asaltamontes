# BUG-198 — Tras cambiar el nombre de usuaria, `currentUser.username` del contexto de auth queda obsoleto hasta recargar

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código); el efecto visible depende de la pantalla
- **Área:** frontend/auth
- **Tarea que lo resuelve:** PR `fix/BUG-197-198-200-profile-session-usernames`
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
- `frontend/src/features/auth/hooks/AuthProvider.jsx:31-62` (`currentUser` se carga una sola vez; el efecto no vuelve a pedir `/me` si ya hay valor).
- `frontend/src/features/users/hooks/UserProfileProvider.jsx:24-33` y `lib/query/invalidations.js:11` (editar el perfil solo actualiza la caché de react-query `me`, no `AuthContext`).
- Consumidores que comparan con `currentUser?.username`: `features/messages/components/conversations.provider.jsx:91,544,546`, `pages/messages/Messages.jsx:206,441,533-588`, `features/events/components/EventCard.jsx:115`, `EventDetail.jsx:236`, `FollowListPage.jsx:119`, `Search.jsx:151`.

## Qué pasa
`EditProfile` cambia el username en el servidor y en la caché `me`, pero `AuthContext.currentUser` sigue con el antiguo. Hasta recargar la página: sus mensajes nuevos llegan con `senderUsername` nuevo y se tratan como de otra persona (burbuja, «borrar» como autora/moderación, marcas de leídos), `EventCard` no detecta que es la organizadora, la lista de seguidoras le ofrece «Seguir» sobre sí misma y el historial de búsquedas se guarda con la clave antigua. Tampoco se actualizan `fullName`, foto ni `isPublicProfile` en `currentUser`.

## Cómo reproducir
Cambiar el username en Ajustes → Editar perfil, abrir un chat y enviar un mensaje: aparece como si lo hubiera enviado otra. Test: render con `AuthProvider`, ejecutar la edición y comprobar `useAuth().currentUser.username`.

## Arreglo propuesto
Tras guardar, `setCurrentUser(prev => ({ ...prev, ...updated }))` con la respuesta del `PATCH`, o derivar `currentUser` de la consulta `me` en lugar de duplicarlo. Test de contrato sobre el username nuevo.

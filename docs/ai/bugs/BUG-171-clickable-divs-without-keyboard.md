# BUG-171 — La fila de persona (`UserCard`) y el título del chat son `div` clicables: no se llega con teclado ni lector de pantalla

- **Estado:** resuelto (PR `fix/BUG-171-keyboard-reachable-rows`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/users · frontend/messages
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, auditoría de accesibilidad de T70d (lectura de código)

## Dónde
- `frontend/src/shared/ui/UserCard.jsx:57` (`<div className="user-card" onClick=…>`)
- `frontend/src/pages/messages/components/ChatPanel.jsx:277` (`<div className="chat-title" onClick=…>`)

## Qué pasa
Abren el perfil (o la info del grupo) con `onClick` en un `div`, sin `role`, sin `tabIndex` y sin teclado. Con un lector de pantalla o un teclado no hay forma de abrir el perfil desde esas filas (UX-20). En `UserCard` el `div` contiene además el botón de seguir, así que no basta con ponerle `role="button"` (no se pueden anidar controles).

## Cómo reproducir
En Buscar o en Seguidoras, recorrer con Tab: el foco salta al botón «Seguir» y nunca al nombre. En un chat abierto, el título no recibe el foco.

## Arreglo propuesto
- `UserCard`: el avatar y el nombre dentro de un `Link` al perfil (como `PostCard`, con la zona de 44 px), y el resto de la fila sin `onClick`.
- `ChatPanel`: el título como `<button type="button">` con el estilo actual.
Con tests de que se llega con el rol `link`/`button` y el nombre accesible.

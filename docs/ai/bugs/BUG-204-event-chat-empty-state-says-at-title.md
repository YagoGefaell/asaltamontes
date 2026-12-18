# BUG-204 — Chat vacío de quedada o grupo dice «Empieza la conversación con @<nombre del chat>»

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/messages
- **Tarea que lo resuelve:** ninguna (PR `fix/ia-203-204`)
- **Detectado:** 2026-12-17, auditoría de UI

## Dónde
`frontend/src/pages/messages/components/ChatPanel.jsx:341`

## Qué pasa
El vacío antepone `@` y usa `selectedChat.name` para todos los tipos de chat. En el chat de la quedada «Cuestas en Castrelos» sale «Empieza la conversación con @Cuestas en Castrelos» (y en un grupo, `@<nombre del grupo>`). Solo tiene sentido en un DM. La cabecera de ese chat también muestra «Demo» como subtítulo sin contexto.

## Cómo reproducir
Con `seed`, entrar como `demo` a Mensajes y abrir el chat «Cuestas en Castrelos» (sin mensajes).

## Arreglo propuesto
En DM, `@${username}`; en quedada o grupo, «Aún no hay mensajes» con «Escribe el primer mensaje abajo.». Test del título por tipo de chat.

# BUG-147 — En el chat, el teclado tapa los últimos mensajes y se cierra al enviar

- **Estado:** resuelto (`fix/BUG-147-chat-keyboard`)
- **Severidad:** alta
- **Confianza:** confirmado (Yago, móvil, 2026-11-19)
- **Área:** frontend/messages
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-19, Yago revisando la app en el móvil

## Dónde
`frontend/src/pages/messages/components/ChatPanel.jsx` (scroll al fondo en las líneas ~150-170, `nearBottomRef`, y el envío del compositor), más su CSS y el anclaje del compositor de T29ae.

## Qué pasa
1. Al tocar el campo de escribir sale el teclado y **tapa los mensajes de abajo**, que son los más recientes. La lista no se recoloca cuando el teclado encoge el área visible: en iOS la `visualViewport` se reduce pero la lista no se entera y conserva su `scrollTop`.
2. Al **enviar** un mensaje el teclado **se cierra**. Lo normal (WhatsApp, Instagram) es que siga abierto para seguir escribiendo. Seguramente el botón de enviar se lleva el foco, o el campo se desmonta o se deshabilita mientras se envía.

## Cómo reproducir
iPhone con la PWA instalada (y Android Chrome): abrir un chat con bastantes mensajes, estando abajo del todo.
1. Tocar el campo de escribir: el último mensaje queda debajo del teclado.
2. Escribir y pulsar enviar: el teclado se cierra.

## Arreglo propuesto
- Al enfocar el campo, y en cada `resize` de `window.visualViewport` mientras está enfocado, si la usuaria estaba cerca del fondo (`nearBottomRef`), volver a llevar la lista al fondo. Ajustar la altura del panel a `visualViewport.height`, o usar `interactive-widget=resizes-content` en el meta viewport donde se soporte, para que el compositor quede pegado encima del teclado.
- Enviar sin perder el foco: `onPointerDown={e => e.preventDefault()}` en el botón de enviar (el foco no sale del campo). El campo no se deshabilita ni se desmonta durante el envío; tras enviar, `inputRef.current.focus()` si antes lo tenía.
- Tests: Vitest del foco tras enviar (el campo sigue siendo `document.activeElement`) y de la vuelta al fondo con un `resize` simulado de `visualViewport`. Prueba manual en iPhone (Yago).

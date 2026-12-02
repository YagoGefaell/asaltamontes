# T54 — Chat: la hora en el globo, y separadores solo con el día

- **Estado:** hecho (commit 20ebbd1e: la hora en el último globo de cada tanda, separadores solo con el día) (revisión de coherencia, D-074, 2026-12-02)
- **Fase:** novena ronda (Yago revisando la app, 2026-11-19)
- **Depende de:** —
- **Rama sugerida:** `feat/T54-chat-message-times`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Hoy, cuando alguien escribe por primera vez en el día, aparece un marcador «Hoy · 18:05» encima del mensaje. Queda mal: mezcla el día con la hora y se repite.

## Contexto
- `frontend/src/pages/messages/components/ChatPanel.jsx`: `markerLabel` (~l. 250) y `.message-time-marker` (~l. 345), que muestran el día y la hora.
- `frontend/src/features/messages/utils/messageDates.js`: `formatDayLabel` («Hoy», «Ayer», fecha larga) y `formatMessageTime`.

## Opciones (Yago, 2026-11-19)
- **A.** El separador solo muestra el día («Hoy», «Ayer», «martes, 18 de noviembre»), y la hora no se ve en ningún sitio.
- **B (recomendada).** Separador solo con el día, como en A, y además la hora pequeña dentro del globo del **último mensaje de cada racha**: mensajes seguidos de la misma persona, sin pasar más de ~5 min entre uno y otro. Es lo que hacen WhatsApp (hora en el globo) e Instagram (agrupa la racha). La hora deja de salir en el separador.

## Alcance (opción B)
### Frontend
- Separador de día: solo `formatDayLabel`, sin la hora.
- Racha: mismo autor y menos de 5 min desde el mensaje anterior. La hora (`formatMessageTime`) va abajo a la derecha del último globo de la racha, en `--text-xs` y color atenuado, sin agrandar el globo más de una línea. Se aplica a los mensajes propios y a los ajenos.
- Los mensajes de sistema y los borrados siguen como hoy.

## Criterios de aceptación
- [ ] Ningún separador muestra la hora.
- [ ] Cada racha muestra su hora una vez, en su último globo.
- [ ] Capturas en oscuro y claro a 360 px (`/ui-review`).

## Tests requeridos
- Vitest de la función que agrupa rachas: autor distinto, más de 5 min y cambio de día cortan la racha.
- Test de render: el separador «Hoy» sin hora y la hora dentro del último globo.

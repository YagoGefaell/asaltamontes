# T89 — Tarjeta de recuerdo compartible

- **Estado:** pendiente
- **Fase:** B · **Área:** quedadas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P5 (brief D-2, D-3) · **Decisión:** D-067.2 (lo que se ve sin sesión)
- **Depende de:** T79, T60 (enlace público)
- **Rama sugerida:** `feat/T89-memory-card`
- **Tamaño:** M

## Alcance
- Tras confirmar asistencia: subir fotos a la quedada (reutiliza `media`, propósito nuevo).
- Tarjeta «Recuerdo» generada en el cliente (canvas) en formato historia (1080×1920): fecha, lugar (ciudad o nombre del punto si es pública), comunidad, nº de asistentes, la foto elegida y «Próxima: [fecha]» con el enlace público de la siguiente (serie o comunidad). Botón «Compartir» (Web Share con imagen; si no, descargar).
- Nunca nombres de otras asistentes en la imagen; caras solo si ella elige la foto.

## Fuera de alcance
- Publicación `recuerdo_quedada` en el feed (Q2, brief D-3).

## Criterios de aceptación
- [ ] Solo quien ha confirmado asistencia sube fotos y genera la tarjeta.
- [ ] La tarjeta no contiene nombres ni el punto de una quedada no pública.
- [ ] El enlace de la tarjeta abre la siguiente quedada (pública).

## Tests requeridos
- IT de la subida (permisos). Componente de la tarjeta (contenido). `/ui-review`.

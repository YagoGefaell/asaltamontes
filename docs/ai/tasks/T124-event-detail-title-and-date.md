# T124 — Ficha de quedada: título entero y fecha una sola vez

- **Estado:** hecho
- **Fase:** Arreglos de interfaz aprobados · 2. Lo de cada semana
- **Depende de:** —
- **Rama sugerida:** `feat/T124-event-detail-title-and-date`
- **Cierra bugs:** —
- **Tamaño:** M

## Objetivo
Que el título se pueda leer entero y que la ficha no repita la fecha ni diga cosas raras («0 fueron», «Entreno de comunidad» sin comunidad).

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/02.png`, `06.png` y `07-entreno.png`, `css/02-b.css`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- El título se corta desde unas 26 letras y se permiten 120.
- En quedadas pasadas, o a siete días o más, la fecha sale dos veces: en naranja y debajo.
- Una quedada pasada puede decir «0 fueron».
- Dice «Entreno de comunidad» aunque no la organice una comunidad. Es Q-6 de la auditoría, que iba en [T112](T112-event-detail-polish.md) (descartada). **De T112 solo se recupera este punto**, aprobado ahora por Yago; lo demás sigue descartado.
- Archivos: `pages/events/EventDetail.jsx` (líneas 351, 390, 394 y 487), `EventDetail.css`, `features/events/utils/eventFormat.js` (`formatWhen`, `EVENT_TYPES`).

## Alcance
### Frontend
- **Título:** la cabecera no cambia. Si el título no cabe, se repite entero justo debajo, al principio del contenido (24 px, negrita). Si cabe, no se repite.
- **Fecha:** la línea naranja solo sale cuando aporta algo: «Hoy», «Mañana», «Este domingo», «En 5 días».
- **Asistentes:** con cero asistentes confirmadas no se muestra el recuento. «1 fue» y «N fueron» siguen igual.
- **Tipo:** «Entreno» si no la organiza una comunidad.
- Anotar el título repetido en `DESIGN.md` §4 «Detalle de quedada».

## Fuera de alcance
- **Descartado por Yago:** una cabecera que crezca con el título, compactar los datos, cambiar su orden y añadir «Van X de Y».
- Las tarjetas (`EventCard.jsx:174` también usa `formatWhen`): no cambian, ahí la fecha larga no se repite.
- El formulario también usa `EVENT_TYPES`: la opción sigue siendo «Entreno de comunidad».

## Criterios de aceptación
- [x] Comprobado con un título corto, uno de 50 letras y uno de 120.
- [x] Comprobado con quedadas de mañana, a 7 días o más y pasadas: la fecha sale una sola vez.
- [x] Comprobado con 0, 1 y 3 asistentes confirmadas.
- [x] «Entreno» sin comunidad y «Entreno de comunidad» con ella; tarjetas y formulario, sin cambios.
- [x] El título repetido aparece y desaparece al cambiar el ancho de la ventana. *(Sustituido en la revisión: la opción de abrir el título aparece y desaparece al cambiar el ancho.)*
- [x] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [x] Textos en español, en femenino, cortos y sin jerga.
- [x] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- `EventDetail.test.jsx`: línea naranja según la fecha, recuento con 0/1/3, tipo con y sin comunidad, título que cabe y que no cabe.

## Cómo quedó (revisión de Yago en la PR #589)
- Yago no quiso el título dos veces: **la cabecera ya no lleva título** (solo atrás y acciones).
- El título va arriba del contenido, en **una línea** con puntos suspensivos; sigue siendo el `h1` de la página.
- Si no cabe (medido, también al cambiar el ancho), el título es un botón de 44 px con una flecha (`aria-expanded`): tocarlo lo muestra entero y tocarlo otra vez lo pliega.

## Notas y riesgos
- Decidir si el título cabe **midiendo**, no contando letras: depende del ancho y de la letra. Debe actualizarse al cambiar el ancho.
- Un lector de pantalla no debería leer el título dos veces (sugerencia, no parte de la maqueta).
- No hacer en paralelo con T127 ni T128: también tocan la ficha.

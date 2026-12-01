# T58 — Propuesta visual y tarjeta de quedada única

- **Estado:** T58a hecho (maquetas y sistema de diseño en `docs/ai/design/q1/` y `DESIGN.md` §2 bis); T58b hecho (`feat/T58b-event-card`): `EventCard` única con variante compacta, `formatWhen` y año en tarjeta, ficha, mapa y avisos; tokens de Q1 en `tokens.css`. «Puede que sí» llega con T62a
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T58a → T58b; T58b depende también de T57a (nivel, terreno, ritmo)
- **Rama sugerida:** `docs/T58a-design-proposal`, `feat/T58b-event-card`
- **Cierra bugs:** BUG-149 (en T58b)
- **Tamaño:** L (2 PRs)
- **Brief:** UX-1 a UX-5, UX-13, UX-14, UX-23, A-1 (año). Decisiones: D-052.4, .15

## Objetivo
Validar con Yago cómo se ve el producto nuevo antes de programarlo (UX-23) y tener una sola tarjeta de quedada que permita decidir si ir sin abrirla, igual en todas partes (UX-1).

## Contexto
- `features/events/components/EventCard.jsx` + `EventCard.css`: bloque de fecha naranja, título, lugar, distancia y desnivel, avatares y «Apuntarme». Lo usan `CommunityProfileTabs`, `Search`, `ProfileTabs` y `EventsCalendar`, cada uno con variantes.
- Tokens en `frontend/src/styles/global.css` y `tokens.css` (T29). `DESIGN.md` describe un estilo «Instagram» que el brief sustituye en lo que choca (D-052.1).
- `utils/eventFormat.js`: `formatDateBadge` y `formatEventDateTime` sin año (BUG-149).

## Alcance

### T58a — Propuesta visual (docs, sin código de la app)
- Maquetas HTML estáticas en `docs/ai/design/q1/` (390 px, claro y oscuro), con capturas en la PR:
  1. **Tarjeta de quedada** en sus contextos: Inicio (franja horizontal), feed, ficha de comunidad, perfil y la variante **sin sesión** (solo «6 de 12 van», sin caras: D-052.4). Más la imagen de vista previa de WhatsApp (1200×630).
  2. **Flujo de creación** de 3 pasos (Qué y cuándo · Dónde · Cómo) con la vista previa en vivo y la pantalla de «publicada» (UX-6, UX-8).
  3. **Ficha de comunidad** (C-1, C-2: Quedadas · Muro · Miembros).
  4. **Menú «+ Crear»** y la barra inferior con texto (Q-1, UX-9, UX-19, D-052.10).
  5. **Ficha de quedada** con «Voy» / «Puede que sí» y la confirmación en el botón (A-1 a A-4, UX-12).
  6. **Estados vacíos** con 2–3 ilustraciones SVG propias (UX-10, D-052.15).
- **Sistema de diseño (UX-13, UX-14):** sección nueva en `DESIGN.md` con los tokens (turquesa para acciones, naranja y amarillo para fecha y tiempo, estados), una escala de **4 tamaños** de texto como máximo, espaciado, radios, sombras y los chips de nivel y terreno (icono + texto + color, nunca solo color: UX-2). Se parte de los tokens que ya existen; no se cambia el logo (D-015).
- La PR no se mergea hasta que Yago valida las maquetas. Lo que pida cambiar se aplica en la misma PR.

### T58b — Componente `EventCard` único
- Un solo componente con variantes de tamaño (`compact` para la franja, `full` para listas), nunca copias por pantalla.
- Estructura de UX-1: bloque de fecha (día, mes y día de la semana), título, fila de chips (distancia · nivel · terreno · ritmo), caras de quien va con «6 de 12» o «Lucía y 5 más van» (UX-4) y botón «Voy» a la derecha. «Nadie se queda atrás» como distintivo. «Quedada de Asaltamontes Vigo ✓» / «Quedada de Lucía» (A-2).
- **Fechas en lenguaje natural** (UX-3): «Hoy 19:30», «Mañana 9:30», «Este domingo», «En 3 días»; fecha completa **con año cuando no es el año en curso** (A-1, BUG-149). Con `Intl` y la zona del evento (D-019). Utilidad compartida con la ficha.
- Sustituye a la tarjeta en perfil, comunidad, búsqueda y calendario.
- Si llega sin datos de asistentes (sin sesión), muestra solo el número.
- El botón «Voy» de la tarjeta usa el mismo flujo de apuntarse que la ficha (hasta T62, el actual).

## Fuera de alcance
Ficha de quedada (T62), flujo de creación (T64), Inicio (T59b), mapa vectorial (Fase 2). La imagen de vista previa dinámica la genera T60a.

## Criterios de aceptación
- [ ] Yago ha validado las maquetas de T58a (UX-23).
- [ ] `DESIGN.md` tiene la sección del sistema de diseño con 4 tamaños de texto como máximo.
- [ ] Hay una única `EventCard` en el código; perfil, comunidad, búsqueda y calendario la usan.
- [ ] Una quedada de marzo de 2027 muestra «2027» en la tarjeta y en la ficha; una de este año, no (A-1).
- [ ] Nivel y terreno se leen con texto, no solo por color (UX-2); contraste AA en claro y oscuro (UX-20).
- [ ] Zona táctil del botón ≥ 44×44 px (UX-18).

## Tests requeridos
- Unitarios de la utilidad de fechas: hoy, mañana, esta semana, otro mes, otro año, otra zona horaria.
- Componente: variante sin sesión sin caras; chips; «Quedada de…».
- `/ui-review` en T58b.

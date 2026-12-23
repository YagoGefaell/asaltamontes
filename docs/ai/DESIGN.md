# DESIGN.md — Guía de diseño de Asaltamontes Female

**Lectura obligatoria antes de tocar cualquier pantalla** (`frontend/src/pages`, `features/*/components`, `shared/ui`, CSS). Complementa a T29 (tokens y componentes) y a D-015 (libertad para mejorar la UI). Antes de abrir una PR con cambios visibles: **`/ui-review`**.

> ## ⚠️ Cambios por el brief de quedadas (D-052, 2026-11-30)
> El [brief](BRIEF-2026-11-30-quedadas.md) cambia la tesis: **la app no compite con Instagram en fotos, sino con el grupo de WhatsApp del club en organizar salidas, y la quedada es el objeto central** (brief §3 y §6.13, con el mismo peso que lo funcional). La guía se reescribe en T58a junto con el sistema de diseño (UX-13). Hasta entonces, **donde esta guía choque con el brief, manda el brief**. Reglas que ya quedan sustituidas:
> - **«La referencia general es Instagram»** (§1): sustituida por la regla del brief: *se entiende en 3 segundos, se hace con una mano, da ganas de ir*. Lo de Instagram que no choca (listas, menús ⋯, hojas inferiores, chat) sigue valiendo.
> - **Barra inferior** (§3): **sigue solo con iconos** (Yago, D-053.1; no se aplica UX-19). En Q1: Inicio · Quedadas · + · Comunidades · Perfil (D-052.10), con la búsqueda en la barra superior. En Q2, Explorar sustituye a Buscar y a Quedadas.
> - **`+` en las cabeceras de Inicio y Quedadas** (§3): se sustituye por el «+ Crear» central de la barra (Q-1, T63). Comunidades conserva el suyo hasta Q2.
> - **Elegir entre 4 o más opciones con desplegable** (§4 Formularios): nivel, terreno, ritmo y plazas van con **chips, selectores y deslizadores** (UX-7).
> - **Opcionales plegados en «Más opciones»** (§4 Formularios): sección secundaria **visible** (Q-2).
> - **Éxito: sin aviso** (§4 Diálogos): se mantiene «ningún pop-up», pero «Voy» confirma en el propio botón con una animación breve (UX-12) y, al publicar una quedada, se entra en ella con la tarjeta final y «Compartir por WhatsApp» (UX-8). Ver D-052, «Interpretaciones».
> - **Perfil con pestañas de contenido** (§4 Perfil): **sin pestañas**, secciones al hacer scroll y un botón «Ver…» por sección. Los contadores Seguidoras · Siguiendo siguen en la cabecera, públicos (D-079, T97). Sustituye a P-2 y P-3 del brief.
> - **Perfil de comunidad con Publicaciones · Quedadas · Miembros + Chat** (§4): **sin pestañas**, próximas quedadas y muro en una sola lista, miembros desde la cabecera y sin chat de comunidad (D-053.5, T65).
> - **Tarjeta de quedada**: una sola, igual en todas partes, con chips de distancia · nivel · terreno · ritmo y la fecha en lenguaje natural con año si no es el actual (UX-1 a UX-4, T58b). **Sin sesión, sin caras ni nombres** (D-052.4).
> - **Nivel fuera** (D-045): el nivel vuelve en la quedada (obligatorio) y en el perfil (opcional), D-052.2.

## 1. Qué app estamos haciendo

Una **red social para mujeres que corren por montaña**, en el móvil. La referencia general es **Instagram**: contenido a pantalla completa, interfaz mínima, un único buscador, perfil con cuadrícula, navegación inferior con 5 destinos. Lo que nos diferencia son las **quedadas** (eventos para correr juntas) y las **comunidades**: son lo que tiene que destacar, lo que no tiene Instagram.

Principios, por orden:
1. **Móvil primero, de verdad.** Se diseña a 360–390 px de ancho y se comprueba con capturas. El escritorio solo tiene que verse bien (columna central de 600 px como máximo), no aprovechar el espacio.
2. **El contenido manda.** Personas, fotos, quedadas. Controles, filtros y cabeceras ocupan lo mínimo: **antes del primer resultado no puede haber más de ~20 % de la pantalla** (unos 170 px a 390×844, sin contar la barra inferior).
3. **Coherencia antes que creatividad.** Si no sabes cómo hacer algo, copia el patrón de la pantalla más parecida que ya exista (§6). Nunca inventes un estilo nuevo de formulario, tarjeta o botón.
4. **Una acción principal por pantalla**, al alcance del pulgar.
5. **Cercana y en femenino.** Textos cortos, tuteo, **siempre en femenino** ("Bienvenida", "Te has unido", "Seguidoras", "Usuarias", "Nombre de usuaria", "Eres la organizadora"; Yago, 2026-10-29), sin jerga técnica ("Error 403" → "No tienes acceso a esta comunidad").

## 2. Identidad

- **Logo**: `frontend/src/assets/logo01.png` (cabra naranja sobre sol amarillo y montañas turquesa). No se cambia ni se redibuja (D-015). Favicon: `frontend/public/favicon.png`.
- **Instagram de la marca**: https://www.instagram.com/asaltamontes_female (referencia de tono y fotografía: deporte real, grupos de mujeres, montaña). Si Yago añade capturas de referencia, irán en `docs/ai/design/`.
- **Colores** (definidos en `frontend/src/styles/global.css`; nunca hex sueltos, `npm run lint` lo comprueba):

| Token | Valor | Uso |
|---|---|---|
| `--primary` | `#178B9F` turquesa (montañas); en claro `#137A8C` (= `--action`) para que el texto turquesa pase AA (T70d) | **Color principal.** Acción principal, enlaces, pestaña activa, foco |
| `--secondary` | `#FFA61A` naranja (cabra) | **Color secundario.** Contadores de no leídos (cabecera de Inicio), bloque de fecha de las tarjetas de quedada. Siempre como fondo con el texto en `--on-secondary` |
| `--accent` | `#FFDA58` amarillo (sol) | **Tercer color, el de menos uso.** Anillo de "quedada hoy" y destacados puntuales. Nunca texto amarillo sobre blanco (texto encima: `--on-accent`) |
| `--background` / `--surface` | gris muy claro / blanco | Fondo de página / tarjetas, hojas y barras |
| `--text-color` / `--text-muted` | casi negro / gris | Texto principal / secundario. `--text-soft` solo para texto grande o deshabilitado (contraste) |
| `--error`, `--success`, `--warning`, `--info` | semánticos | Solo para estados, nunca decorativos |

  - Jerarquía de la marca (Yago, 2026-10-28): **turquesa → naranja → amarillo**, que coincide con los nombres de los tokens (`--primary`, `--secondary`, `--accent`).
  - Iconos de interfaz: los de la **cabecera** en `--text-color` (blanco en oscuro, como Instagram: Yago, 2026-11-18, T29at), los de la **barra inferior** en gris medio (`--text-muted`), todos iguales entre sí, nunca en turquesa ni en negro. El turquesa en un icono indica estado activo (barra inferior) o que es un botón principal. Los títulos de la cabecera, en `--text-color`.
  - **Cabeceras sin línea y con el fondo de la página** (Yago, 2026-11-18, T29at): `PageHeader` y las cabeceras propias (Buscar) van sobre `--background` (negro en oscuro), sin `border-bottom`; opacas porque son sticky. El `theme-color` de `index.html` coincide con `--background` (hay test). **Barra inferior:** también sobre `--background` y sin línea (Yago eligió esta opción, 2026-11-19). Lo mismo para los bloques de perfil y de comunidad (cabecera, acciones, pestañas): sobre `--background`, nunca un gris de fondo.
  - **Contadores de la cabecera** (Yago, 2026-11-18, T29aw): pequeños para el tamaño del icono, siempre con el componente `shared/ui/CountBadge` (nunca un globo a mano), en `--secondary`. **Punto** (8 px visibles) en **Notificaciones y Mensajes**: solo importa que hay algo nuevo (Yago, 2026-11-30, D-053.6; antes Mensajes llevaba número). Los chats silenciados no lo encienden (D-049). El punto va **un poco hacia dentro**, tapando algo más la esquina del icono (unos 2 px más que hoy; Yago, 2026-11-30). Es decorativo (`aria-hidden`): el número va siempre en el `aria-label` del enlace («Mensajes, 3 sin leer»). El globo del icono de la app (D-046.4) no cambia. Anillo del color de la cabecera para separarlo del icono.
  - **Publicaciones sin caja** (T29av): las de comunidad y las de perfil van sobre el fondo de la página, nunca sobre `--surface`.
  - Proporción orientativa: 85 % neutros, 10 % turquesa, ~4 % naranja, ~1 % amarillo. Si una pantalla parece "toda turquesa", sobra color (p. ej. avatares de iniciales grandes y botones rellenos repetidos).
  - Texto sobre `--primary` → `--on-primary`. Modo oscuro por `prefers-color-scheme`: todo con tokens y se revisa en la captura oscura.
  - **Modo oscuro negro** (Yago, 2026-11-06, T29ap): fondo `#000`, superficies elevadas (hojas, menús, tarjetas, campos) apenas por encima (`#0d0d0d`–`#121212`) y bordes discretos (`#1f1f1f`–`#262626`). **Listas de contenido sin divisorias** (feed, personas, comunidades): separadas solo por espacio; las listas de ajustes y filas con fondo propio sí van agrupadas en cajas.
- **Tipografía**: Inter / system-ui. Escala de 4 tamaños de `tokens.css` (`--text-xs`, `--text-sm`, `--text-base`, `--text-2xl`; §2 bis). Títulos de pantalla `--text-2xl` en negrita; cuerpo `--text-base`; metadatos `--text-sm` en `--text-muted`. Nada de MAYÚSCULAS en botones o etiquetas (hoy "GUARDAR CAMBIOS", "PRINCIPIANTE": a corregir).
- **Iconos**: los de **cabecera y acciones** (atrás, `+`, campana, chat, filtros, mapa/lista, ⋯, ajustes) son de **trazo fino**, `react-icons/fi` (Feather), todos del mismo set (Yago, T29au, 2026-11-18); `react-icons/fa` queda para la barra inferior y los iconos rellenos de contenido. Ajustes = engranaje (`FiSettings`), igual en el perfil propio y en el de comunidad (Yago, PR 456; sustituye a las tres líneas `FiMenu`). No mezclar con emojis como iconos de interfaz (el feed de `Home` usa 🤍💬📤: a sustituir).
- **Espaciado y radios**: solo tokens (`--space-*`, `--radius-sm|md|lg|pill`). Margen lateral de página `--space-4` (16 px).

## 2 bis. Sistema de diseño de la Fase Q1 (UX-13, T58a)

**Fuente de verdad:** [`design/q1/q1.css`](design/q1/q1.css) y las maquetas de [`design/q1/`](design/q1/README.md). T58b y T70 llevan estos tokens a `frontend/src/styles`. Donde esta sección choque con §2, manda esta.

**Regla resumen (brief §6.13):** se entiende en 3 segundos, se hace con una mano, da ganas de ir.

### Color: tres papeles, del logo
| Papel | Token propuesto | Valor | Para qué |
|---|---|---|---|
| Acción | `--action` | `#137A8C` | Botones rellenos («Voy», «Publicar», «Unirme»), pestaña activa. Es un turquesa algo más oscuro que el de la marca porque **`#178B9F` con texto blanco da 4,0:1 y no pasa AA** (UX-20); `#137A8C` da 5,0:1 |
| Marca | `--brand-turquoise` | `#178B9F` | Iconos, mapa, avatar de la comunidad, todo lo que no lleva texto blanco encima |
| Acción suave | `--action-soft` / `--action-text` | `#E3F2F4` / `#0F6574` | «Ya vas», chip de nivel, opción elegida en un formulario |
| Tiempo | `--time` | `#FFA61A` | **Fecha y tiempo**: bloque de fecha, contadores de avisos. Texto encima `#222` |
| Tiempo en texto | `--time-text` | `#8A4B00` (oscuro: `#FFB547`) | «Mañana 19:30», «En 3 días», «Hoy · » / «Mañana · » delante del título del día en el calendario de Quedadas |
| Destacado | `--highlight` | `#FFDA58` | Muy poco: «Nadie se queda atrás», «Primera quedada» (siempre en su versión suave) |
| Peligro | `--danger` | `#C62828` | Cancelada, borrar. Único color de estado además de los anteriores |

### Texto: 4 tamaños (UX-14)
24 px (título de pantalla, número del día) · 16 px (cuerpo, título de tarjeta, botones, campos; nunca menos en un campo, por iOS) · 14 px (metadatos, chips) · 12 px (bloque de fecha y etiquetas pequeñas). Pesos 400, 600 y 700. `--text-lg` y `--text-xl` ya no existen (T70a).
- Tokens: `--text-2xl` (24) · `--text-base` (16) · `--text-sm` (14) · `--text-xs` (12). Ningún `font-size` en px, rem o em suelto: `npm run lint` lo comprueba (`scripts/check-type-scale.mjs`).
- Los **iconos** (svg a `1em`, glifos como ‹ › ×) no son texto: `--icon-md` (20 px, el normal) y `--icon-lg` (36 px, el hueco de la foto en `ImageUploader`). Las iniciales del `Avatar` escalan con su tamaño (estilo en línea).
- Títulos de hoja inferior, de sección y botones: 16 px; contadores grandes (paneles de admin) y nombre de grupo: 24 px.
- **Títulos de bloque** dentro de una pantalla («Usuarias para seguir», «Próximas cerca de ti», «Comunidades recomendadas» en Inicio; «Quedadas», «Comunidades», «Organizas» en el perfil): discretos, 14 px, peso 400, `--text-muted`; nunca en negrita (Yago, PR 463 y 464). Clase compartida `.section-title` (`shared/ui/SectionTitle.css`).

### Espacio, radios y sombras
Múltiplos de 4; margen lateral 16 px. Radios: 8 (campos), 14 (tarjetas y bloque de fecha), 22 (hojas), píldora (chips y botones). Sombra **solo en lo que flota**: tarjetas de la franja de Inicio, hojas inferiores y barra de acción.

### Tarjeta de quedada (UX-1 a UX-4)
- **Una sola**, en dos tamaños: completa (listas, comunidad, perfil) y compacta (franja de Inicio, 272 px, dos chips). En el feed de Inicio no hay tarjetas de quedada verticales: solo la franja (D-082).
- **Bloque de fecha** naranja: mes en mayúsculas arriba, día grande y día de la semana en minúsculas abajo, como una hoja de calendario («DIC / 2 / mar»). Así «mar» (martes) no se confunde con marzo. Con año si no es el actual. En curso, el bloque sigue igual y el cuándo empieza por un **punto turquesa de 8 px y «En curso»** en texto turquesa («● En curso · desde las 10:00»), sin bloque relleno, píldora ni animación (Yago, PR 463). Lo mismo en la ficha («● En curso · termina a las 12:00»).
- Al lado: **cuándo** en naranja y en lenguaje natural («Mañana 19:30 · Castrelos»), **título** (2 líneas como mucho) y **quién organiza** («Quedada de Asaltamontes Vigo ✓» / «Quedada de Irene»).
- **Chips**: distancia · nivel · terreno · ritmo, siempre con icono y texto. Nivel con tres barras (1, 2, 3 rellenas; «Todos», las tres en contorno) y fondo de acción suave; terreno con su icono (asfalto, pista, trail, mixto); «Nadie se queda atrás» en amarillo suave.
- **Pie**: caras y «Lucía y 5 más van · 6 de 12» (sin límite de plazas, sin el número); a la derecha, una acción: «Voy» · «Ya vas» · «Puede que sí» · «Lista de espera» · «En espera · 3.ª» · «Organizas» · «Borrador» · «Cancelada».
- **Sin sesión**: solo «3 de 6 van», sin caras ni nombres (D-052.4).

### Botones y acción principal
- Una acción principal por pantalla, rellena en `--action` (UX-5). En las fichas va en una **barra fija abajo** (UX-18; los formularios siguen con el botón al final, §4).
- Al pulsar «Voy», el propio botón se transforma en «¡Te esperamos el jueves!» con un pequeño rebote, que se quita con reducir movimiento (UX-12). Sin pop-ups.

### Formularios (sustituye en Q1 a lo que diga §4)
- Elegir con **chips grandes** (44 px, icono + texto), **pasos +/−** (distancia, plazas) y **deslizador doble** (ritmo), nunca con desplegables ni texto libre (UX-7).
- Crear quedada en **3 pasos con barra de progreso** y la **vista previa de la tarjeta** arriba en cada paso (UX-6). **Sin botón «Guardar borrador»**: al salir con algo escrito se guarda sola como borrador, y una línea discreta lo dice («Si sales, se guarda como borrador»; D-053.4).
- **Todo formulario de crear en varios pasos** (crear quedada, crear comunidad) usa la misma estructura: `StepBars` arriba (una barra por paso, sin nombres en pantalla, se pueden pulsar) y `StepActions` fijo abajo con «Siguiente» hasta el último paso; cada paso se valida al pasar al siguiente (`shared/forms/`, Yago PR 454).
- Lo opcional en una sección **visible** «Más detalles · opcional», nunca plegada (Q-2).
- **Lo que falta para publicar** se marca en rojo en su campo al tocar «Publicar», y el botón lleva al primero (Q-4, T104). Nivel y terreno empiezan elegidos («Todos los niveles», «Mixto»); la distancia, no.

### Estados vacíos y carga (UX-10, UX-11)
- **Solo texto, corto y pequeño** (14 px, gris), con un enlace como acción si hace falta: «Aún no hay quedadas. Organiza la primera». **Sin ilustraciones ni iconos** (Yago, D-053.2). Componente: `shared/ui/EmptyNote` (T86b); el enlace solo si ella puede hacer algo (en el perfil de otra, solo el texto).
- Solo donde hace falta: comunidad, quedadas, perfil y mensajes. **En Inicio no hay estado vacío**: sin quedadas cerca, la franja no sale; sin zona, una línea «Ve las quedadas de tu zona · Usar mi ubicación».
- **«Primeros pasos» va en su perfil, no en Inicio** (D-069, T86a, T101; Yago, 2026-12-08). Solo para usuarias nuevas (sin ninguna quedada o con la cuenta de menos de 30 días), bajo «Editar perfil», en el bloque suave de «¿Fuiste?». Cinco filas de una línea, sin explicaciones: «Pon tu foto ›» y «Preséntate en una línea ›» (abren Editar perfil con ese campo enfocado), «Pon tu zona · Usar mi ubicación», «Únete a <su comunidad> ›» y «Apúntate a una quedada ›» (a la próxima cerca de ella). Junto al título, «n de 5» en gris (sin barra, porcentaje ni puntos). Cada paso se marca solo (✓ y texto en gris, sin acción) y una ✕ la cierra. Un paso hecho se ve con ✓ una vez y en la siguiente visita ya no sale (el contador sí lo cuenta); con todos hechos, la tarjeta completa se ve una vez y después se cierra para siempre, como con la ✕ (Yago, PR 489). Antes de su primera quedada no hay línea «Aún no has ido a ninguna quedada»: ese paso ya está en la tarjeta.
- Para lo que pida una imagen (retos, logros), **emojis**, no dibujos propios (D-053.3).
- Carga con esqueletos con la forma de la tarjeta.

### Barra inferior (D-052.10, D-053.1)
Inicio · Quedadas · **+** · Comunidades · Perfil, **solo iconos** (con `aria-label`), 52 px. El «+» central es un botón turquesa relleno, sin flotar. La búsqueda, en la cabecera.

### Ficha de comunidad (D-053.5)
- **Sin pestañas ni filtros.** Cabecera breve: foto, nombre con sello, «Vigo · 48 miembros ›» (tocarlo abre la lista de miembros), una línea con días habituales y niveles, las capitanas, y «Unirme».
- Debajo, **una sola lista**: primero las próximas quedadas por fecha (V-4) y después el muro (avisos de las capitanas) por recencia. Las quedadas ya hechas van en una tira horizontal aparte, «Últimas quedadas» (PR 456).

## 3. Estructura y navegación

- **Barra inferior** (T63, D-052.10, D-053.1): **Inicio · Quedadas · + · Comunidades · Perfil**. El `+` central es un botón turquesa relleno (`--action`), sin flotar, y abre la hoja **«Crear»**. **Notificaciones y Mensajes** van en la cabecera de Inicio, arriba a la derecha, **los dos con un punto** y no con un número (D-053.6); el número va en el `aria-label`. Antes (T29g): Inicio · Buscar · Quedadas · Comunidades · Perfil.
- **Cabecera de Inicio** (Yago, 2026-11-04; T63): **sin logo**. La **búsqueda** va **a la izquierda**, y Notificaciones y Mensajes a la derecha.
- **Cabecera de pantalla**: una línea, 56 px como mucho: título a la izquierda, 1–2 iconos de acción a la derecha. En pantallas de detalle: flecha atrás + título. Nada de botones grandes rellenos en la cabecera ("Crear quedada" → icono `+` o botón flotante).
- **Acción de crear** (T63, sustituye a lo anterior): el **`+` de la barra** abre una hoja «Crear» con cada opción, su icono y una línea (UX-9): **Quedada** primero y destacada, luego **Publicación**. Crear una quedada son 2 toques desde cualquier pantalla con barra (Q-1). Inicio y Quedadas ya no tienen `+` en la cabecera; **Comunidades conserva el suyo** para crear comunidad hasta C-4/C-5 (Fase 2). Nunca botón flotante ni botón ancho. La comunidad de una publicación se elige en el selector «Publicar en» del propio formulario; ni el perfil ni la comunidad llevan botón de publicar. Toda creación es una **pantalla aparte** (`/events/new`, `/communities/new`, `/posts/new`), nunca un panel dentro de la lista.
- **Búsqueda** (T63): un icono en la cabecera de Inicio, Quedadas y Comunidades que abre `/search` (hasta que llegue Explorar).
- **Barra inferior solo con iconos**, sin etiquetas (Yago, 2026-10-29). **Baja (52 px más la zona segura) y la pestaña activa solo cambia el color del icono**, sin fondo ni otro tamaño (Yago, 2026-11-05). Inicio sale resaltada desde la primera pantalla (`/` redirige a `/home`). El contenido deja el hueco de la barra más un margen (`--bottom-nav-height` + `--space-4`).
- **Zona segura**: la barra inferior y los botones fijos respetan `env(safe-area-inset-bottom)`; el contenido deja hueco para la barra (no queda tapado el último elemento, p. ej. los botones de «me gusta» y comentarios de una publicación con foto grande).
- **Sin barra inferior en los formularios** (Yago, 2026-11-04): ninguna pantalla de crear, editar o enviar la muestra (crear comunidad, crear y editar quedada, publicar, denunciar, editar perfil y cualquier formulario nuevo), igual que Ajustes, Moderación y el chat abierto. Se mantiene en las cinco pestañas, perfiles, detalles y listas.
- **Flecha atrás** (Yago, 2026-11-04): vuelve **a la pantalla de la que venías** (historial del navegador), por muchas pantallas que se hayan encadenado. Solo si se entró directamente por URL (enlace compartido, recarga) va a la pantalla «padre» lógica. Nunca a una ruta fija cuando hay historial (p. ej. salir de un chat abierto desde Comunidades vuelve a Comunidades, no a Mensajes).
- **Iconos iguales para lo mismo** en toda la app: el chat siempre con el icono de la cabecera de Inicio.
- **Estado vacío sin botón grande cuando la cabecera ya tiene `+`** (Yago, 2026-11-04): p. ej. sin comunidades, solo el texto; se crea con el `+`.

## 4. Patrones obligatorios

### Buscar
- **Un único buscador** en `/search`, como Instagram: un campo arriba y, al escribir, pestañas **Todo · Personas · Comunidades · Quedadas** (pestañas de texto, deslizables). "Todo" muestra unas pocas de cada tipo con "Ver todas". Sin texto: búsquedas recientes y sugerencias (comunidades cercanas, próximas quedadas), no una lista de todas las usuarias.
- Las pantallas de Comunidades y Quedadas **no tienen buscadores propios ni lupa**: se busca desde la pestaña Buscar (Yago, 2026-10-29).

- **Explorar** (Buscar sin texto, T53b): mosaico de 3 columnas en el que cada pieza tiene la forma de su foto (vertical 1×2, horizontal 2×1, cuadrada 1×1), en orden y sin huecos (`features/search/utils/exploreMosaic.js`). Nunca una cuadrícula de miniaturas cuadradas que recorte las fotos. Al tocar una pieza se abre el **visor** (`/search/explore/:id`, T53c): publicaciones como en Inicio, desde la tocada hacia abajo, solo con la flecha atrás y sin barra inferior.
### Filtros
- **Quedadas** (Yago, 2026-11-18, T51a): **sin hoja de filtros ni icono de filtro**. Debajo de la cabecera, un selector compacto «Todas | Mías» (`ui/Tabs`, 44 px, nada más antes de la primera quedada), recordado en la sesión (`sessionStorage`). «Mías» = organizadas, apuntadas y en lista de espera, y al final un botón «Ver anteriores» con las de los últimos 30 días. Vistas (T51b): **lista · calendario · mapa**, tres iconos pequeños en la cabecera junto al `+` (el activo en turquesa; a 360 px caben sin recortar). El calendario es mensual, de lunes a domingo, con hoy marcado, un punto naranja por quedada (hasta 3) y la lista del día elegido debajo; se pasa de mes con flechas o deslizando. La búsqueda por texto, tipo o ciudad se hace en Buscar.
- En otras pantallas con filtros: **como mucho una fila de chips deslizable** (altura ~40 px) con los de uso diario, y el resto en una **hoja inferior** que se abre con un chip "Filtros" con el número de activos ("Filtros · 2").
- La hoja de filtros tiene "Aplicar" y "Quitar filtros".
- **Color del contador de filtros activos** (Yago, 2026-11-04): se queda en **turquesa** (`--primary`, texto `--on-primary`). Un filtro activo es un **estado seleccionado**, como un chip marcado. El **naranja** (`--secondary`) queda para contadores de avisos (no leídos) y para la fecha de las quedadas.
- Prohibido: `<select>` o campos de texto sueltos como filtros visibles en la pantalla, varias filas de controles, campos de ciudad/provincia separados. Si un filtro casi nadie lo usa, se quita.
- «Lista · Calendario · Mapa» no es un control segmentado a todo el ancho: son tres iconos pequeños en la cabecera, junto al `+`.

### Listas
- **Personas** y **resultados**: filas (`UserCard`: avatar 44–48 px, nombre, @usuario, una acción a la derecha). No tarjetas en cuadrícula.
- **Comunidades**: filas o tarjetas horizontales compactas (imagen 56 px, nombre, ciudad · miembros, botón Unirse pequeño). Una cuadrícula de 2 columnas con avatar enorme muestra 4 comunidades por pantalla: no.
- **Conversaciones** (Mensajes): filas sin borde, como Comunidades; contador de no leídos (número) en lugar de un punto; en privados, el `@usuaria`.
- **Quedadas**: tarjeta con la **fecha bien visible** (bloque día/mes en naranja), título, lugar y distancia/desnivel en una línea de metadatos, avatares de asistentes apilados y "Apuntarme". Es la tarjeta más característica de la app: cuidarla.
- Carga: `Skeleton` con la forma real de la fila, nunca un spinner a pantalla completa. Paginación con scroll infinito o "Cargar más" (`Button` `ghost`).
- Vacío: `EmptyNote`, una frase y **un enlace** como acción («Aún no hay quedadas. Sé la primera en organizar una»; §2 bis). Error: mensaje + "Reintentar".

### Perfil (propio y ajeno)
- Cabecera compacta: avatar de 80–96 px a la izquierda y, a la derecha, los contadores **Seguidoras · Siguiendo**, públicos (D-079). Debajo, nombre, bio (sin nivel, D-045) y los botones de acción («Editar perfil» o «Seguir» + «Mensaje»).
- **Debajo, secciones al hacer scroll, sin pestañas ni filtros** (D-079, T97). La estructura (no el aspecto) sigue el perfil de Duolingo:
  - cada sección tiene un título corto y un resumen (un número, una fila horizontal o las 2–3 primeras);
  - si hay más, un enlace «Ver todas» a una pantalla de detalle;
  - una sección sin contenido no se muestra en el perfil ajeno.
- Orden: Quedadas (asistidas y las que organiza) · Comunidades · Logros (cuando existan) · Publicaciones, al final.
- Perfil privado sin aprobación: solo la cabecera, con sus contadores.
- Nunca textos de relleno («Aquí podrías agregar logros…»).

### Perfil de comunidad
- Mismo esqueleto que el perfil de usuaria: avatar a la izquierda, contadores (Miembros · Quedadas), descripción, ciudad, botones con el **mismo estilo** que Seguir/Mensaje (Unirse/Miembro; sin botón de chat desde T65c: el chat de comunidad está archivado y se lee desde Ajustes → «Chat archivado»).
- **Capitanas encima de Unirse/Miembro** (PR 456): los dos primeros avatares superpuestos y «Capitanas: Irene, Bea y 3 más» (como la agrupación de las notificaciones); una sola enlaza a su perfil, varias abren la pantalla de miembros.
- **Debajo de la descripción** (PR 456), una línea de texto gris con icono: la ciudad (zona cuando llegue T82). La verificada se ve solo por el sello junto al nombre, sin texto aparte.
- Bajo los botones (T65a, C-1/V-4): **«Próxima quedada»** con la tarjeta de quedada (sin próxima, **nada**: ni bloque ni línea). Después, **«Últimas quedadas»** (etiqueta pequeña discreta: `--text-xs`, peso normal, `--text-muted`; no un título en negrita): tira de tarjetas compactas con scroll horizontal (la de «Próximas cerca de ti»), la más reciente primero, que carga más al llegar al final; si solo hay una, su tarjeta ocupa todo el ancho; sin quedadas pasadas, nada.
- Debajo, **sin pestañas** (T65b, D-053.5): una sola lista con el resto de próximas quedadas por fecha y después el muro (publicaciones de las capitanas) por recencia. Los comentarios de una publicación se abren en una **hoja inferior** desde el botón de comentarios, no en otra pantalla. Tocar «Miembros» en la cabecera abre su pantalla (`/communities/{slug}/members`): filas (`UserCard`) con buscador si son muchas, nunca la cuadrícula completa de avatares en la portada.

### Detalle de quedada
- La cabecera **no lleva título**, solo atrás y acciones. El título va una sola vez, arriba del contenido (24 px, negrita, `h1`), en una línea. **Si no cabe, tocarlo (flecha, 44 px) lo muestra entero** y tocarlo otra vez lo pliega (T124, revisión de Yago). Arriba, la foto de portada solo si la quedada tiene imagen; sin imagen no hay portada (ni fondo de color).
- **Un solo botón principal** (Apuntarme / «Apuntada», relleno turquesa suave sin icono; tocarlo sale de la quedada). Una fila de iconos con texto **debajo del mapa** (Yago): Chat · Calendario · Compartir · Cómo llegar. «Eres la organizadora» es una etiqueta junto al título, nunca un botón deshabilitado.
- Etiquetas (tipo, km · m+, plazas) en una sola línea de metadatos o una fila deslizable, sin saltar a una segunda línea.

### Notificaciones
- Como Instagram: **al entrar, todas cuentan como vistas** (el contador de Inicio se limpia); durante esa visita las nuevas siguen resaltadas. Sin botón «marcar todas como leídas».
- Dos grupos como mucho: «Nuevas» (las no leídas al entrar) y «Anteriores»; con uno solo, sin cabecera. No leída = punto naranja, sin fondo. Sin persona detrás, icono gris del tamaño del avatar (calendario en las de quedada), nunca la campana amarilla (T117).
- Las filas con acción la llevan a la derecha: «Seguir también» / «Siguiendo» en «te ha empezado a seguir»; Aceptar / Rechazar en solicitudes. El resto de la fila abre el destino.

### Chat
- Burbujas: las mías a la derecha en el color principal; las de otras a la izquierda.
- En grupos, los mensajes seguidos de la misma autora (< 5 min, sin separador de día ni mensaje del sistema por medio) forman un bloque con un **avatar pequeño a la izquierda de la primera burbuja y el nombre de usuario (sin @) encima de ella, una sola vez por bloque** (Yago, 2026-11-13). Al tocar el avatar se abre el perfil, y al volver del perfil se vuelve al mismo chat. Sin etiquetas de rol en el chat.
- Denunciar: nunca en la cabecera del chat. Un mensaje de otra se denuncia desde el menú de su pulsación larga («Denunciar», antes de «Eliminar»; brief S-1, T68); ver «Denunciar» en Diálogos y avisos. Chat privado: tocar la cabecera abre el perfil, cuyo ⋯ tiene «Bloquear» y «Denunciar». La hoja de una participante en la info del grupo no lleva «Denunciar» (se va a su perfil).
- Enviar: botón redondo con la flecha de enviar, apagado sin texto. El campo crece con el texto.
- **Chat en modo «Solo la moderación puede escribir»** (T37, D-033): quien no puede escribir ve, en lugar del compositor, un texto centrado «Solo la moderación puede escribir en este chat».
- **Con el teclado abierto**, el campo de escribir queda pegado encima del teclado y se ve lo que se escribe, sin tener que hacer scroll (iPhone y Android).
- **Opciones de un mensaje: mantener pulsado** (Yago, 2026-11-04), como WhatsApp o Instagram: un menú flotante junto al mensaje con **Copiar texto**, **Ver perfil** (mensajes de otras en grupos) y **Eliminar** (los propios siempre, D-030; los ajenos solo la moderación, con la jerarquía del servidor). Sin botones ni papeleras al lado de cada mensaje. En escritorio, también con clic derecho. Un mensaje borrado por su autora se ve como «Mensaje eliminado».
- Cabecera: avatar + nombre; debajo, `@usuaria` (privado) o los participantes (grupo). Tocar la cabecera abre el perfil o la info. Nunca estados falsos («En línea» sin presencia real).
- Info del grupo como WhatsApp: foto y nombre centrados y editables en el sitio, ajustes en filas, participantes con acciones en una hoja inferior al tocar la fila.

### Formularios
**El estilo de referencia es el original de Yago**: `LoginForm`, `RegisterForm` y `EditProfile`, construidos con `shared/forms/Input` y `shared/forms/Button`.
- Siempre `Input` (también `as="select"` y `as="textarea"`), con `label` visible encima del campo y el error debajo (`FormError`, ya incluido en `Input`). Nunca `<input>`/`<select>` con clases propias por pantalla (`community-creator-*`, `moderation-input`…).
- Una columna en móvil. Como mucho dos campos cortos en la misma fila (fecha + hora); nunca tres.
- Botón principal `Button` `primary` a todo el ancho **al final del formulario** (nunca fijo abajo: Yago, 2026-10-29). Un solo botón principal; el resto `secondary`/`ghost`.
- Elegir entre opciones: con 4 o más, desplegable (`Input as="select"`), no chips. Los chips son para filtros de uso diario (§4 Buscar).
- Teclados correctos: `type="email"`, `inputMode="numeric|decimal"`, `autoComplete`. Tamaño de letra de los campos ≥ 16 px (si no, iOS hace zoom).
- Formularios largos (crear quedada): secciones con un título corto (`SectionCard` o `fieldset` con `legend`) y, si hace falta, pasos. Los opcionales, plegados en "Más opciones".
- Validación al salir del campo y al enviar, con los mismos mensajes que el backend (`config/constants.js`).

### Ajustes
- **Filas de Ajustes** (Yago, 2026-11-04), igual en los de usuaria y en los de comunidad:
  - **Lista agrupada**: secciones con título y filas separadas por una línea, no tarjetas sueltas.
  - **El chevron (›) solo en filas que abren otra pantalla**, también si son rojas («Eliminar cuenta ›»).
  - **Tres puntos (⋯) en filas que abren un desplegable u hoja de acciones** (Yago, 2026-11-09), p. ej. las filas de Miembros: sugiere «más opciones» y no «otra pantalla».
  - **Una acción directa** («Cerrar sesión en todos los dispositivos», «Cerrar sesión») va como **botón de texto sin chevron**, con una línea que explica qué hace; la destructiva en rojo y **sin caja ni fondo**.
  - **Un sí/no** es una fila con el texto a la izquierda (hasta 2 líneas) y un `ToggleSwitch` de ancho fijo a la derecha, que nunca se aplasta.
  - **Elegir entre opciones** («Quién puede escribirme»): fila con el valor actual a la derecha que abre su pantalla con la lista de opciones. Sin `select` sueltos.
- `SettingsLayout` + `SectionCard` + filas con `ToggleSwitch` o con chevron que llevan a la subpantalla. Mismo patrón en ajustes de usuaria y de comunidad.
- La subpantalla lleva su propio título («Editar perfil», «Privacidad»…), no «Ajustes».
- «Cerrar sesión» al final, en **texto rojo sin caja ni fondo**. Lo delicado de la cuenta (cerrar sesión en todos los dispositivos, cambiar contraseña, borrar cuenta) va en una subpantalla **Seguridad**.
- **Sin hojas inferiores en Ajustes** (Yago, 2026-11-04): cada fila abre su propia pantalla (también «Enviar feedback» e «Instalar app»). Una hoja solo si es imprescindible (confirmar algo irreversible).
- **Moderación**: la sección «Moderación» de Ajustes tiene una fila por sección (Denuncias, Feedback, y para ADMIN Verificaciones e Invitaciones), y cada una abre **su propia pantalla** con su cabecera y sus acciones, sin pestañas que lo mezclen todo.

### Diálogos y avisos
**Ningún pop-up intrusivo, en ninguna parte** (Yago, 2026-10-29): ni avisos flotantes (`Toast`), ni ventanas en medio de la pantalla, ni `alert()`/`confirm()`.
- **Éxito: sin aviso.** El resultado lo dice solo. Al crear algo (comunidad, quedada, grupo, publicación), entras directamente en lo creado. Al guardar, vuelves a la pantalla anterior con el cambio a la vista. Los controles cambian ellos mismos («Seguir» → «Siguiendo», el interruptor se mueve, la foto nueva aparece).
- **Errores: en el sitio**, junto a lo que falló. En formularios, `FormError` encima del botón o el error del campo. En listas y botones sueltos, un texto rojo pequeño junto al control, que desaparece al reintentar. Sin conexión: el aviso inline que ya tiene el chat.
- **Única excepción: el aviso de cookies** (Yago, 2026-11-03, T29u). Es una barra fija abajo, por encima de la pantalla y del pie legal, sin fondo oscuro ni bloquear nada. Al pulsar «Entendido» desaparece y no vuelve a salir.
- **Confirmar solo lo que no se puede deshacer** (borrar comunidad, transferir la propiedad, expulsar, salir de un grupo sin poder volver, borrar la cuenta). Se pregunta en una **hoja inferior** (`BottomSheet`), nunca en una ventana centrada. Lo reversible se hace al momento, sin preguntar: silenciar, bloquear o desbloquear, dejar de seguir, cerrar sesión.
- Menús de "más opciones" (⋯) (Yago, 2026-11-04): **menú flotante (bocadillo)** anclado al botón que lo abre, con la lista de acciones; la destructiva en rojo y al final. Se cierra al tocar fuera, con Escape o al elegir. Lo mismo para las opciones de un mensaje (mantener pulsado). **Una hoja nunca abre otra hoja**.
- **Hojas inferiores** solo para filtros, comentarios, listas largas y confirmar lo irreversible. Se abren **sin abrir el teclado** y **sin enfocar ningún campo, tampoco los formularios de Invitaciones o Feedback** (el teclado solo sale cuando se toca el campo; Yago, 2026-11-04) y se cierran **deslizando hacia abajo** (desde el asa, la cabecera o el contenido cuando está arriba del todo), además de tocando fuera.
- **Denunciar** (Yago, 2026-11-01): siempre es una opción **dentro de un menú ⋯**, nunca un botón suelto al lado de otra acción (como «me gusta») ni un icono por elemento. Una usuaria se denuncia solo desde el ⋯ de su perfil; un comentario, desde el ⋯ de ese comentario (junto a «Eliminar» si puede); publicación, comunidad y quedada, desde su ⋯; un mensaje del chat, desde el menú de su pulsación larga (T68). Sin mensajes sueltos. El formulario **no se abre como segunda hoja** encima de otra hoja o menú: «Denunciar» navega a su propia pantalla (`/report?type=…&target=…`, cabecera «Denunciar…» con «Volver») y al terminar o volver regresa al sitio de origen.

### Táctil y accesibilidad
- Objetivo táctil ≥ 44×44 px (`--touch-min`), también iconos.
- Nada que dependa de `hover`. Los estilos `:hover` van dentro de `@media (hover: hover)`: en táctil, una fila **nunca se queda resaltada** al hacer scroll con el dedo encima. Foco visible (`:focus-visible`). Iconos sin texto con `aria-label`.
- Contraste AA: texto pequeño nunca en `--text-soft` ni sobre `--primary-soft`.
- Texto blanco solo sobre `--action` (o `--danger-fill` en borrar), nunca sobre `--primary` ni `--primary-light`: `#178B9F` da 4,0:1 (T70d; lo comprueba `src/styles/contrast.test.js` junto con los pares de tokens en claro y oscuro).
- Un botón que por diseño mide menos de 44 px de alto (filas, enlaces dentro de un texto) amplía su zona sin moverse: `::before` transparente con `inset: min(0px, calc((100% - var(--touch-min)) / 2)) 0` o `padding`/`margin` de `calc((var(--touch-min) - 1lh) / 2)` (T70d).
- Tamaños de letra siempre en `rem` (tokens), para que respeten el tamaño de letra del sistema; nada en `px` salvo lo que escala con su caja (iniciales del avatar).

## 5. Componentes disponibles (`frontend/src/shared/`)

Antes de crear uno, busca aquí. Si falta algo genérico (p. ej. `BottomSheet`, `Tabs`, `Chip`, `PageHeader`), créalo en `shared/ui/` con test, en su propia PR o en la primera que lo necesite, y úsalo en todas partes.

| Componente | Para qué |
|---|---|
| `forms/Button` | Toda acción. Variantes `primary`, `secondary`, `danger`, `ghost`, `outline`; `loading` |
| `forms/Input` | Todo campo (`as="select"`, `as="textarea"`), con `label` y `error` |
| `forms/FormError` | Error de formulario general |
| `ui/Avatar` | Foto o iniciales; tamaños |
| `ui/UserCard` | Fila de persona con botón de seguir |
| `ui/SectionCard` | Bloque con título en ajustes y formularios |
| `ui/ToggleSwitch` | Interruptor en ajustes |
| `ui/EmptyNote`, `ui/Skeleton` | Vacío (una línea gris con un enlace, T86b) y carga. `ui/EmptyState` queda para errores |
| `ui/BottomSheet` (confirmación) | Confirmar lo irreversible (ver «Diálogos y avisos»). `Modal`, `ConfirmModal` y `Toast` se retiran en T29s: no usarlos en pantallas nuevas |
| `ui/PageHeader`, `ui/Tabs`, `ui/Chip` + `ChipRow`, `ui/BottomSheet` | Cabecera de pantalla, pestañas, fila de chips y hoja inferior (T29c; el botón flotante se retiró en T29k) |
| `ui/ImageUploader`, `ui/AvatarUploader` | Subida de imágenes |
| `ui/NavBar`, `layouts/MainLayout`, `layouts/SettingsLayout` | Estructura |

## 6. Si no sabes por dónde tirar

1. ¿Existe ya una pantalla parecida? Copia su estructura y sus componentes. Orden de preferencia: pantallas originales de Yago (acceso, perfil, editar perfil) → chat (T29b-chat) → el resto.
2. ¿Qué haría Instagram? (Buscar, perfil, listas, menús ⋯, hojas inferiores.) Para lo propio (quedadas): apps deportivas como Strava o Komoot.
3. Elige lo **más simple**: menos controles, menos colores, menos texto.
4. Si la decisión cambia la estructura (navegación, qué hay en cada pestaña), propónla en la PR y no la impongas.

## 7. Antipatrones vistos en la app (no repetir)

Detectados en las capturas del 2026-10-27 (390×844):
- **Quedadas**: cabecera con botón ancho "Crear quedada", control Lista/Mapa a todo el ancho, 5 chips, 2 `<select>` y un campo "Ciudad": ~35 % de la pantalla antes del primer resultado.
- **Comunidades**: tres buscadores (nombre, ciudad, provincia) y tarjetas en cuadrícula con avatar enorme: solo caben 4 comunidades.
- **Buscar**: solo busca personas y, vacío, lista a todas las usuarias.
- **Formularios distintos para lo mismo**: crear/editar comunidad con `<input>` propios (`CommunityCreatorPanel`, `CommunityEditForm`) frente a `Input`/`Button` en perfil y quedadas; el formulario de quedada pone 3 campos por fila.
- **Perfil** con texto de relleno y sin contenido; **Inicio** con publicaciones e historias de mentira ("User 1", "120 likes" en inglés) y emojis como iconos.
- Barra inferior con 7 iconos; mayúsculas en botones y etiquetas.
- `window.confirm()` para cerrar sesión, desbloquear y dejar de seguir (`SettingsMenu`, `PrivacySettings`, `Profile`) en lugar de `Modal`.

Detectados en las capturas del 2026-10-29 (auditoría de la tercera ronda, T29j–T29p):
- Dos patrones de crear: `+` en la cabecera que abre un panel en Comunidades y botón flotante que abre otra pantalla en Quedadas.
- Detalle de quedada con tres botones apilados a todo el ancho, uno de ellos deshabilitado («Eres la organizadora»).
- Perfil de comunidad con todos los miembros en cuadrícula de avatares grandes en la portada.
- Mensajes en tarjetas con borde mientras el resto de listas son filas.
- Tarjetas de sugerencias de Inicio tan grandes que dos filas llenan la pantalla.
- Subtítulo de relleno «Todavía no hay mensajes» en cada comunidad; «Seguidores» en masculino; subpantalla de perfil titulada «Ajustes»; cerrar sesión en cajas rosas.
- Páginas que se pueden desplazar ~80 px sin contenido debajo.
- Avisos flotantes de éxito en 15 sitios («Comunidad creada», «Cambios guardados», «Imagen subida»…), unos 20 errores también flotantes y ventanas centradas para confirmar acciones reversibles.
- Chat: `@usuaria` encima de cada mensaje en los grupos, botón «Enviar» de texto, «En linea» fijo en los privados (no hay presencia), «Toca para ver el grupo» junto a un icono ⓘ que hace lo mismo. Info del grupo con el nombre repetido (título + campo + «Guardar nombre») y «Hacer admin» / «Expulsar» en cada fila, partiendo los nombres letra a letra.

## 8. Verificación

- **`/ui-review`** (`.claude/skills/ui-review/SKILL.md`): capturas a 390 px y 360 px, claro y oscuro, con `npm run shots`, revisión contra esta guía y capturas antes/después en la PR.
- Las PRs de UI siguen D-015: propias (`feat(ui)` / `refactor(front)`), sin mezclar con cambios funcionales.

### Publicaciones de comunidad (Yago, 2026-11-04, D-032)
- Las firma **la comunidad**: avatar de la comunidad, nombre con sello de verificada y enlace a ella. No aparece quién la escribió.
- Solo el equipo de esa comunidad ve una línea discreta «Publicado por @usuaria».

### Datos al navegar (Yago, 2026-11-04, D-031)
- Lo que hace la usuaria se ve en todas las pantallas afectadas sin recargar (seguir, publicar, unirse, apuntarse…).
- Volver a una pantalla no la deja en blanco: se muestra lo que ya había mientras se refresca lo que puede haber cambiado (feed, notificaciones, chats).


# Panel de administración

**Cómo se hizo (T121, 2026-12-18).** BD del stack `-p asaltamontes-dev` con el seed, que ahora crea la cuenta de personal `admin_demo` / `Montana-2026-admin` (solo perfil `seed`). Backend de esta rama y Vite desde esta rama, Chromium móvil 390 px claro y oscuro. Se recorrieron `/admin/status|metrics|users|users/demo|reports|feedback|verifications|invites|zones` y `/admin/communities/trail-vigo/captains`. Sin errores de consola. El oscuro no tiene problemas propios (mismo contraste y jerarquía que el claro). Datos de demo escasos: sin denuncias, comentarios, invitaciones ni solicitudes de sello, así que se vieron sobre todo estados vacíos.

| Estado | Métricas | Usuarias |
|---|---|---|
| ![estado](img/admin-status.png) | ![métricas](img/admin-metrics.png) | ![usuarias](img/admin-users.png) |

| Verificaciones | Invitaciones | Zonas |
|---|---|---|
| ![verificaciones](img/admin-verifications.png) | ![invitaciones](img/admin-invites.png) | ![zonas](img/admin-zones.png) |

### A-1 · La pestaña activa no se ve en Feedback, Verificaciones, Invitaciones y Zonas · Bug · S · impacto medio
Las 8 secciones no caben a 390 px (se ven 4). La fila se desplaza, pero al entrar en una de las 4 últimas (o por enlace directo) no se lleva la pestaña activa a la vista: ninguna aparece subrayada y no se sabe en qué sección se está. Registrado como [BUG-205](../bugs/BUG-205-admin-tabs-active-tab-offscreen.md).

### A-2 · Filtro de denuncias con `<select>` · Gusto · S · impacto bajo
«Tipo de contenido» es un desplegable nativo bajo las subpestañas Abiertas/Descartadas/Resueltas. DESIGN pide chips o hoja inferior para filtrar. Es un panel interno: se puede dejar.

### A-3 · Invitaciones: barra blanca solo con «+» · Gusto · S · impacto bajo
Bajo las pestañas queda una franja blanca con el «+» a la derecha y nada más. Con la lista vacía, el texto ya explica qué hacer. Propuesta: botón «Crear invitación» en el estado vacío o el «+» en la cabecera.

### A-4 · Jerga y nombres mezclados · Gusto · S · impacto bajo
- Verificaciones: «Otra comunidad (identificador)» y «Comunidad a renombrar (identificador)» piden el slug sin decirlo. Propuesta: «Dirección de la comunidad (p. ej. trail-vigo)».
- Capitanas: el título de la pantalla dice «Capitanas» y el texto dice «Las coordinadoras solo se designan…». Usar un solo nombre.

### A-5 · Resto correcto
Cabecera con menú «···» (solo «Cerrar sesión»), tarjetas de cifras de Estado y Métricas legibles, tabla semanal sin desborde, filas de usuarias con avatar e información en dos líneas, ficha de usuaria con acciones claras («Suspender cuenta» en rojo como acción destructiva), estados vacíos con `EmptyState` y texto en femenino. La fila de chips de Usuarias se corta a la derecha («En borr…»), pero es la fila desplazable de siempre.

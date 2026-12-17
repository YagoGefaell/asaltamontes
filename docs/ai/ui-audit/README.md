# Auditoría de UI/UX por secciones (2026-12-17)

Pedida por Yago: que la app se vea bien, sea intuitiva e interactiva y **sin exceso de opciones**; lo importante, donde toca. Los bugs pesan más que el pulido.

**Cómo se hizo.** Stack `-p asaltamontes-dev` con datos de demo (perfil `seed`), Vite desde esta rama, Chromium móvil 390 px claro (360 px y oscuro en perfil, notificaciones, ajustes, quedadas). Se recorrió como `demo` (organizadora y capitana) y como `lucia.trail` (usuaria sin nada creado). Los datos de demo son escasos (2 quedadas, sin fotos), así que no se vio la app «llena». **No cubierto:** panel de administración (el seed no tiene personal; solo se comprobó que `demo` rebota a `/`), estados de error de red, teclado real de iOS (solo simulado con viewport bajo), subida de fotos.

Cada hallazgo está marcado **Bug** (funcional, con archivo `docs/ai/bugs/`) o **Gusto** (propuesta a valorar). Esfuerzo S/M/L; impacto alto/medio/bajo. Respeta lo ya decidido: formularios guiados con «Siguiente» fijo (PR 430/434), sin pop-ups, avisos legales en Ajustes.

## Qué cambiaría primero (por orden)

1. **Inicio sin quedadas** (`01-inicio` I-1, M, alto). El brief pone la quedada en el centro y Inicio es solo un muro de texto; a una usuaria nueva le sale una pantalla casi vacía con «Usuarias para seguir». Un bloque «Tus próximas quedadas / Cerca de ti» arriba es el cambio que más acerca la app al brief.
2. **Crear quedada, paso 1** (`02-quedadas` Q-4, M, alto). Cuatro radios de organizador + «Ver más» + visibilidad + tipo antes de «Siguiente»; sin foto primero. Es la acción central del producto y arranca con ~8 decisiones. El paso 3 además exige distancia, nivel y terreno.
3. **Registro y acceso** (`10-acceso` A-1..A-3, S, alto). Etiquetas y botones en Title Case contra DESIGN, dos campos de contraseña, placeholders de puntos que parecen valores rellenos y banner de cookies que tapa el final del formulario. Es la primera impresión y el arreglo es barato.
4. **Publicar con la foto primero** (`09-publicar` P-1, S, medio). Hoy un `<select>` «Publicar en» abre el formulario y la foto es un botón pequeño al final; contra la preferencia de Yago y contra DESIGN (select solo con 4+ opciones).
5. **Mensajes mezcla tres tipos de chat sin distinguirlos** (`05-mensajes` M-1/M-2, S, medio) y **calendario de Quedadas que se come el 55 % de la pantalla** (`02-quedadas` Q-1, M, medio).

Siguen, de menos a más gusto: ficha de quedada (etiqueta «Entreno de comunidad» sin comunidad, duplicidad «Nadie se queda atrás»), botones «Solicitar/Unirse» teal en cada fila de Buscar, campana amarilla en notificaciones, bloque legal de Ajustes.

## Bugs nuevos (registrados, sin arreglar)

- **BUG-203** (media, confirmado): al pasar de una comunidad a otra sin desmontar la pantalla, la ficha salta a la anterior (`CommunityProfileDetail.jsx`).
- **BUG-204** (baja, confirmado): chat de quedada o de grupo vacío dice «Empieza la conversación con @Cuestas en Castrelos» (`ChatPanel.jsx:341`).

## Índice

| Archivo | Sección |
|---|---|
| [01-inicio.md](01-inicio.md) | Inicio |
| [02-quedadas.md](02-quedadas.md) | Quedadas: lista, mapa, ficha, crear |
| [03-comunidades.md](03-comunidades.md) | Comunidades: lista, ficha, ajustes |
| [04-buscar.md](04-buscar.md) | Buscar y explorar |
| [05-mensajes.md](05-mensajes.md) | Mensajes y chat |
| [06-perfil.md](06-perfil.md) | Perfil propio y ajeno |
| [07-notificaciones.md](07-notificaciones.md) | Notificaciones |
| [08-ajustes.md](08-ajustes.md) | Ajustes |
| [09-publicar.md](09-publicar.md) | Menú «+» y Publicar |
| [10-acceso.md](10-acceso.md) | Acceso, registro, primeros pasos |
| [11-admin.md](11-admin.md) | Panel de administración (no auditado visualmente) |

## Lo que ya está bien (no tocar)

Barra inferior con «+» central y hoja «Crear» (Quedada / Publicación); ajustes de comunidad como lista agrupada con «Borrar comunidad» en rojo sin caja; chat con envío fijo y campo visible con el teclado simulado; bloque de fecha naranja en tarjetas de quedada; tema oscuro sin blancos sueltos en lo revisado; perfil privado con explicación clara.

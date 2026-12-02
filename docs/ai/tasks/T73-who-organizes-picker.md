# T73 — Elegir quién organiza la quedada

- **Estado:** pendiente
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T61 (y T72 para la opción «Solo mis seguidoras»)
- **Rama sugerida:** `feat/T73-who-organizes`
- **Tamaño:** S (solo frontend)
- **Decisión:** D-057.2 (Yago en la PR 409)

## Objetivo
Que al crear una quedada se vea de un golpe quién la organiza y se cambie con un toque: la comunidad, yo dentro de una comunidad, o yo por mi cuenta. Hoy son dos controles separados y poco claros: un desplegable «Organizar en» y un interruptor «En nombre de la comunidad».

## Contexto
- `EventForm.jsx`: el desplegable de comunidad (`communityId`), «Quién puede verla» (`visibility`) y el interruptor `hostedByCommunity`, que solo ven las capitanas (D-054).
- `getEventCommunitiesRequest`: las comunidades en las que puede organizar, con su `role`.
- DESIGN §2 bis: elegir con chips grandes (44 px) o filas con icono, nada de desplegables (UX-7).

## Alcance
- Bloque «¿Quién la organiza?», al principio del formulario, con una fila (o chip grande) por opción:
  - **Yo, por mi cuenta**, con mi avatar (`communityId` vacío).
  - Por cada comunidad suya: **Yo, en {comunidad}** (`communityId`, `hostedByCommunity: false`).
  - Por cada comunidad en la que es capitana: **{comunidad} ✓**, «en nombre de la comunidad» (`communityId`, `hostedByCommunity: true`).
  - Con muchas comunidades, las primeras y «Ver más» en una hoja inferior.
- Debajo, «Quién puede verla» según la opción: «Todas» / «Solo miembros» con comunidad; «Todas» / «Solo mis seguidoras» por su cuenta (cuando exista T72). Y la línea de T61.
- Desde la ficha de una comunidad, «Crear quedada» abre el formulario con esa comunidad ya elegida (`?community=`).
- En la edición no se cambia (como hoy): se muestra quién la organiza, sin poder tocarlo.
- La vista previa de la tarjeta (T64a) dice «Quedada de …» según la opción.

## Criterios de aceptación
- [ ] Las tres formas de organizar se eligen con un toque, sin desplegables ni interruptores.
- [ ] Solo las capitanas ven la opción «{comunidad} ✓».
- [ ] Desde una comunidad, el formulario llega con ella elegida.

## Tests requeridos
- Componente: opciones según comunidades y rol, el payload de cada opción y el preseleccionado desde la comunidad. `/ui-review`.

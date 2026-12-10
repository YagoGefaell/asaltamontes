# Checklist de diseño (resumen de DESIGN.md)

Resumen para revisar o tocar una pantalla existente sin leer [`DESIGN.md`](DESIGN.md) entero (~40 KB). **Manda `DESIGN.md`**: si algo no cuadra, gana la guía. Al **diseñar una pantalla nueva**, lee la guía (§2 bis, §4 y §6).

Además de esta lista, lee en `DESIGN.md` §4 **solo la subsección de la pantalla que tocas**:
`awk '/^### Chat/{p=1;print;next} /^##/{p=0} p' docs/ai/DESIGN.md`
(Buscar · Filtros · Listas · Perfil (propio y ajeno) · Perfil de comunidad · Detalle de quedada · Notificaciones · Chat · Formularios · Ajustes · Diálogos y avisos · Táctil y accesibilidad).

## Siempre
- **Primer resultado visible sin scroll**: controles y filtros ≤ ~20 % de la altura. Nada de páginas que se desplacen sin contenido debajo.
- **Modelo**: imita la pantalla existente más parecida (DESIGN §6). Componentes de `frontend/src/shared/` (`Input`, `Button`, `UserCard`, `SectionCard`, `EmptyNote`, `Skeleton`, `BottomSheet`, `ToggleSwitch`…), nunca `<input>`/`<select>` con clases propias.
- **Una sola acción principal** por pantalla. Botones sin mayúsculas. Textos en femenino, cortos y sin jerga ni relleno («Aquí podrías…»). Nunca estados falsos («En línea»).
- **Color**: mayoría de neutros; turquesa (`--primary`) para acciones y estados seleccionados (también el contador de filtros); naranja (`--secondary`) solo para avisos no leídos y la fecha de las quedadas; amarillo casi nunca; iconos de cabecera y barra inferior en `--text-muted`.

## Listas y filtros
- Personas, resultados, conversaciones y comunidades en **filas**, no tarjetas en cuadrícula. Quedadas: tarjeta con el bloque de fecha naranja.
- Carga con `Skeleton` de la forma real; nunca spinner a pantalla completa. Vacío: `EmptyNote` con una frase y un enlace. Error: mensaje + «Reintentar».
- Filtros: como mucho **una fila de chips** deslizable; el resto en hoja inferior («Filtros · 2») con «Aplicar» y «Quitar filtros». Prohibidos `<select>` o campos sueltos como filtros visibles y varias filas de controles. Quedadas no tiene filtros ni buscador propio: se busca en Buscar.

## Formularios
- Siempre `Input` (también `as="select"`/`"textarea"`), label encima y error debajo. Una columna; como mucho dos campos cortos por fila.
- Botón principal `primary` a todo el ancho **al final** del formulario, nunca fijo abajo. 4 o más opciones → desplegable, no chips.
- Teclados correctos (`type`, `inputMode`, `autoComplete`) y letra de los campos ≥ 16 px.

## Diálogos y avisos
- **Ningún pop-up**: ni `Toast`, ni ventanas centradas, ni `alert()`/`confirm()`. Éxito sin aviso (se entra en lo creado o se vuelve con el cambio a la vista). Errores en el sitio, junto a lo que falló.
- Confirmar **solo lo irreversible**, en `BottomSheet`. Lo reversible, al momento.
- Menú ⋯ = bocadillo anclado al botón, la acción destructiva en rojo y al final. **Una hoja nunca abre otra hoja.** Las hojas se abren sin enfocar ningún campo y se cierran deslizando hacia abajo.
- «Denunciar» siempre dentro de un menú ⋯ y en su propia pantalla (`/report?...`), nunca como botón suelto.
- Ajustes: lista agrupada; chevron solo si abre otra pantalla, ⋯ si abre un menú; sin hojas inferiores; «Cerrar sesión» en texto rojo sin caja.

## Táctil, móvil y accesibilidad
- Objetivos táctiles ≥ 44×44 px (`--touch-min`). `:hover` solo dentro de `@media (hover: hover)`; `:focus-visible`; `aria-label` en iconos sin texto.
- Contraste AA, también en **oscuro**: texto pequeño nunca en `--text-soft` ni sobre `--primary-soft`.
- Nada cortado ni desbordado a 360 px; el último elemento no queda bajo la barra inferior; con el teclado abierto, el campo de escribir se ve.

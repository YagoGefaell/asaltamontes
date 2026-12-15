# BUG-170 — Con dos o más quedadas en «Próximas cerca de ti», la página de Inicio se desplaza en horizontal

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** probable
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, al atender la revisión de la PR #464 (T97a)

## Dónde
`frontend/src/features/events/components/UpcomingNearStrip.css` (`.upcoming-strip`) y `frontend/src/features/events/components/EventCard.css:400` (`.event-card__sr`)

## Qué pasa
El texto para lectores de pantalla de la tarjeta (`.event-card__sr`) va con `position: absolute`, y ni la tarjeta ni la fila tienen un ancestro posicionado. Su bloque contenedor pasa a ser la página, así que el `overflow-x: auto` de la fila no lo recorta: las tarjetas que quedan fuera de la pantalla ensanchan el documento y la página entera se puede arrastrar de lado. En el perfil (fila de «Organizas», PR #464) pasaba exactamente esto: el documento medía 662 px a 390 px de ancho con dos tarjetas o más, y se ha resuelto con `position: relative` en la fila. En Inicio no se ha podido ver porque los datos de ejemplo solo tienen una quedada cercana.

## Cómo reproducir
Con dos o más quedadas próximas en la zona de la usuaria, abrir `/home` a 390 px: `document.documentElement.scrollWidth` es mayor que 390 y la página se mueve de lado.

## Arreglo propuesto
`position: relative` en `.event-card` (lo arregla en todas las filas que usen la tarjeta) o, como mínimo, en `.upcoming-strip`. Comprobarlo con dos o más tarjetas en la fila.

## Resolución (2026-12-15)
La causa ya no está en `main`: #463 (T59c, `a893bcac`) quitó `.event-card__sr` de la tarjeta. Medido con Playwright en `/home` a 390 px (claro y oscuro) con cuatro tarjetas en la franja (una «En curso»): `scrollWidth` = 390 antes y después. Como protección, `.upcoming-strip` lleva `position: relative`, igual que `.pf-events` del perfil: si la tarjeta vuelve a tener texto oculto posicionado, se queda dentro de la fila.

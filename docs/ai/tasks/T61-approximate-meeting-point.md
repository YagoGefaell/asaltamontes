# T61 — Punto exacto o zona aproximada según quién organiza

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T57a (`hosted_by_community`)
- **Rama sugerida:** `feat/T61-approximate-meeting-point`
- **Tamaño:** M
- **Brief:** §4 (punto exacto), A-3, S-2, E-4. Decisiones: D-052.4, .17

## Objetivo
Proteger a las organizadoras de quedadas personales sin verificación de identidad: hasta apuntarse solo se ve una zona aproximada.

## Alcance
### Backend
- `events.point_visibility` (`EXACT`/`APPROXIMATE`). Por defecto: `EXACT` si la organiza una comunidad **verificada** (`hosted_by_community` y `verified_at`); `APPROXIMATE` en el resto. La organizadora de una quedada personal puede ponerla en `EXACT`.
- Con `APPROXIMATE`, quien **no** está apuntada (`GOING`) ni es la organizadora o el equipo de la comunidad recibe:
  - en lugar de `latitude/longitude`, un centro desplazado de forma **estable** (derivado del `publicId`, no aleatorio en cada petición, para que no se pueda promediar) y un `approxRadiusM` (500 m propuesto);
  - en lugar de `meetingPointName`, solo la ciudad o el barrio (`city`).
- Se aplica en **todas** las salidas: detalle, listas, búsqueda y mapa, franja de Inicio, feed, perfil, comunidad, `.ics`, recordatorios de quien no va, API pública y `og:*` de T60 (S-2). En lista de espera o «Puede que sí» tampoco se revela.
- Al apuntarse (`GOING`), la respuesta ya trae el punto exacto.
### Frontend
- Ficha y mapa dibujan un círculo para la zona aproximada, no un pin (A-3, E-4). Texto: «El punto exacto se ve al apuntarte».
- En el formulario, interruptor «Mostrar el punto exacto a todas» en quedadas personales.

## Criterios de aceptación
- [x] Ningún endpoint devuelve las coordenadas exactas ni el nombre del punto de una quedada aproximada a quien no va.
- [x] El centro aproximado es el mismo en todas las peticiones de una quedada.
- [x] Las quedadas de comunidad verificada muestran el punto exacto a todas.
- [x] Al apuntarse se ve el punto exacto sin recargar.

## Tests requeridos
- Integración por cada endpoint de la lista (parametrizado), con usuaria apuntada, en espera, organizadora y ajena; estabilidad del desplazamiento.

## Notas y riesgos
- Datos personales y permisos: `security-reviewer`.
- Al cambiar el punto de una quedada aproximada, el desplazamiento se recalcula y se avisa solo a las apuntadas.

## Implementación (PR de T61)
- **El centro no se deriva del `publicId`**: el `publicId` es público y el código también, así que cualquiera podría deshacer el desplazamiento. Se sortea **una vez** (uniforme en un círculo de 500 m alrededor del punto) y se guarda en `events.public_latitude/public_longitude` (V50). Es estable en todas las peticiones. Al mover el punto, el centro se mueve con él (mismo desplazamiento en metros): varias ediciones pequeñas no dan centros independientes que promediar. Solo se vuelve a sortear al pasar a `APPROXIMATE`.
- **Solo la organizadora** pone `EXACT` una quedada personal (403 a las capitanas, que sí pueden editarla por D-026 y pueden ocultarlo). En el formulario de edición el interruptor solo se le muestra a ella.
- `CHECK` en V50: todo punto tiene su centro público. `scripts/seed/seed.sql` (prueba de carga) crea sus quedadas en `EXACT`.
- Con `EXACT`, `public_latitude/longitude` es el propio punto. El filtro del mapa (`minLat…`) y el círculo de «Próximas cerca de ti» filtran por ese centro público: una caja diminuta no sirve para localizar el punto exacto. La búsqueda `q` no busca en el nombre de un punto aproximado.
- Los listados proyectan **ya ocultos** (`selectSummary`) y una consulta más por página devuelve el punto a quien puede verlo. Un listado nuevo que olvide ese paso enseña de menos, nunca de más.
- `.ics` sin derecho: solo la ciudad, sin `GEO`.
- Mover solo el punto de una quedada aproximada avisa (`EVENT_UPDATED`) solo a las `GOING`.
- **T60** (ficha pública y `og:*`): debe usar la misma regla; sin sesión nunca hay derecho, así que siempre la zona.

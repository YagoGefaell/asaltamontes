# T61 — Punto exacto o zona aproximada según quién organiza

- **Estado:** pendiente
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
- [ ] Ningún endpoint devuelve las coordenadas exactas ni el nombre del punto de una quedada aproximada a quien no va.
- [ ] El centro aproximado es el mismo en todas las peticiones de una quedada.
- [ ] Las quedadas de comunidad verificada muestran el punto exacto a todas.
- [ ] Al apuntarse se ve el punto exacto sin recargar.

## Tests requeridos
- Integración por cada endpoint de la lista (parametrizado), con usuaria apuntada, en espera, organizadora y ajena; estabilidad del desplazamiento.

## Notas y riesgos
- Datos personales y permisos: `security-reviewer`.
- Al cambiar el punto de una quedada aproximada, el desplazamiento se recalcula y se avisa solo a las apuntadas.

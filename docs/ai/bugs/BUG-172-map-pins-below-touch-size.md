# BUG-172 — Los pines del mapa de Quedadas miden 25 × 41 px, por debajo de la zona táctil de 44 px

- **Estado:** resuelto (PR `fix/BUG-172-map-pin-touch-size`: el `<img>` del pin mide 44 × 44 con el dibujo de 25 × 41 centrado por un `padding` transparente)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, auditoría de accesibilidad de T70d (medición en el navegador a 390 px)

## Dónde
`frontend/src/features/events/components/mapSetup.js` (iconos `myEventIcon`, `otherEventIcon`, `meetingIcon`: el pin por defecto de Leaflet, 25 × 41 px)

## Qué pasa
En la vista de mapa de Quedadas cada pin abre su ficha, pero su zona táctil es de 25 px de ancho (UX-18 pide 44 × 44). Con dos pines cerca es fácil tocar el que no es. Los botones + y − del mapa ya se agrandaron a 44 px en T70d.

## Cómo reproducir
Quedadas → vista de mapa en un móvil: tocar el borde de un pin no lo abre. Medido con `getBoundingClientRect()` del `img.leaflet-marker-icon`.

## Arreglo propuesto
Un `L.divIcon` propio (o el pin de la maqueta Q1, `docs/ai/design/q1/q1.css` `.map__pin`) de 44 px de ancho con el dibujo centrado, o un `::before` transparente que amplíe la zona sin cambiar el dibujo. Revisar a la vez que el pin de «las tuyas» siga distinguiéndose (T56b).

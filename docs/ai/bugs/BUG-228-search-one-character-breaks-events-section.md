# BUG-228 — Buscar con un solo carácter (o más de 80) deja la sección «Quedadas» en error

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/search
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-22, bug hunt de búsqueda y Explorar (lectura de código)

## Dónde
`frontend/src/pages/search/Search.jsx` (`searching = query.length > 0`, y la llamada a `getEventsRequest({ q: query })`) y `backend/.../event/service/EventService.java:449` (`Q_MIN = 2`, `Q_MAX = 80` -> `BadRequestException`).

## Qué pasa
El front lanza la búsqueda de quedadas con cualquier texto no vacío. El endpoint de quedadas exige entre 2 y 80 caracteres y responde 400. Mientras ella escribe, tras el debounce de 300 ms con una sola letra, «Personas» y «Comunidades» devuelven resultados pero «Quedadas» enseña la alerta «El texto de búsqueda debe tener entre 2 y 80 caracteres» con «Reintentar» (que nunca funcionará). Lo mismo con pegar más de 80 caracteres. En la pestaña «Quedadas», la única pantalla es ese error.

## Cómo reproducir
Ir a Buscar, escribir «a» y esperar medio segundo (pestaña Todo o Quedadas).

## Arreglo propuesto
En `Search.jsx` no pedir quedadas si `query.length < 2` y recortar a 80 (o `maxLength` en el campo); con 1 carácter, mostrar solo personas y comunidades (y en la pestaña Quedadas una línea «Escribe al menos 2 letras»). Test en `Search.test.jsx`.

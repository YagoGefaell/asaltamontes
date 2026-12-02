# T78 — Límite de quedadas abiertas y aviso de posible duplicado

- **Estado:** pendiente
- **Fase:** A · **Área:** quedadas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P13 · **Decisión:** D-062
- **Depende de:** T75 (saber qué es oficial)
- **Rama sugerida:** `feat/T78-open-events-limit`
- **Tamaño:** S–M

## Objetivo
Evitar que una sola cuenta llene la oferta y que se creen dos quedadas casi iguales.

## Alcance
### Backend
- Al publicar (crear publicada o publicar un borrador): si la organizadora ya tiene **3** quedadas futuras publicadas que no estén firmadas por una comunidad oficial, 409 con «Ya tienes 3 quedadas abiertas. Publica esta cuando pase alguna». Exentas: capitanas de comunidades oficiales y lo firmado por una comunidad oficial. Los borradores no cuentan. Valor en `asaltamontes.events.max-open-per-user`.
- `GET /api/events/similar?startsAt&lat&lng`: quedadas visibles para ella a ≤ 1 km y ± 1 h (en la configuración), máximo 3.
### Frontend
- El formulario consulta similares al tener fecha y punto y muestra, sin bloquear: «Ya hay una quedada cerca a esa hora: [tarjeta]. ¿Te apuntas a ella?».
- El error del límite se ve en el botón de publicar («qué falta», T57c).

## Criterios de aceptación
- [ ] La cuarta quedada abierta no se publica (sí se guarda como borrador); las excepciones funcionan.
- [ ] El aviso de duplicado aparece con fecha y punto cercanos, y no impide publicar.
- [ ] El aviso no muestra quedadas que ella no puede ver.

## Tests requeridos
- IT del límite y sus excepciones; IT de similares con visibilidad (`COMMUNITY`, amigas). Componente del aviso.

# T78 — Límite de quedadas abiertas y aviso de posible duplicado

- **Estado:** hecho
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
- [x] La cuarta quedada abierta no se publica (sí se guarda como borrador); las excepciones funcionan.
- [x] El aviso de duplicado aparece con fecha y punto cercanos, y no impide publicar.
- [x] El aviso no muestra quedadas que ella no puede ver.

## Tests requeridos
- IT del límite y sus excepciones; IT de similares con visibilidad (`COMMUNITY`, amigas). Componente del aviso.

## Interpretaciones (se confirman en la PR)
- «Comunidad oficial» = comunidad **verificada** (✓, D-077). «Capitana» = propietaria o moderadora no expulsada (como en T59d).
- «Futuras» = publicadas que **aún no han empezado**; las canceladas y las ya empezadas no cuentan.
- El límite es de la **organizadora** de la quedada, también cuando una capitana publica un borrador firmado por una comunidad no verificada.
- Una capitana que deja de serlo vuelve a tener límite, pero lo que firmó en nombre de una comunidad verificada no cuenta.
- El aviso solo se muestra al crear o publicar un borrador (no al editar una publicada) y enseña la más cercana en hora.

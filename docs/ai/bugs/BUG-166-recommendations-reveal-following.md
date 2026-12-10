# BUG-166 — Las recomendaciones de usuarias dejan deducir a quién sigue otra

- **Estado:** abierto
- **Severidad:** media
- **Confianza:** probable
- **Área:** backend/recommendation
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; cambia el comportamiento de T32, lo decide Yago)
- **Detectado:** 2026-12-10, revisión de seguridad de T90 (`security-reviewer`)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/recommendation/UserRecommendationRepository.java`, CTE `fof` («las que siguen las que sigo»).

## Qué pasa
D-072 hace privadas las listas de seguidoras y siguiendo: solo las ve ella (T90). Pero `GET /api/recommendations/users` propone como candidatas a las cuentas que siguen las que sigo, y esa fuente pesa mucho en la puntuación. Una cuenta que sigue solo a X (perfil público, sin aprobación) recibe como recomendaciones sobre todo la lista de siguiendo de X. Repitiéndolo con varias cuentas nuevas se reconstruye buena parte de esa lista.

Se mezcla con otras fuentes (`mates`, `local`, `top`), así que la deducción es estadística, no exacta.

## Cómo reproducir
1. M sigue solo a X (pública). X sigue a A, B y C, sin relación con M.
2. M pide `GET /api/recommendations/users`: A, B y C salen arriba.

## Arreglo propuesto
A elegir (Yago):
- limitar `fof` a las aristas de amigas (seguimiento mutuo), o
- exigir al menos 2 caminos distintos (`n >= 2`) para que una candidata entre por `fof`, o
- quitar `fof` como fuente de candidatas y dejarlo solo como señal de orden con al menos 2 seguidas en común.

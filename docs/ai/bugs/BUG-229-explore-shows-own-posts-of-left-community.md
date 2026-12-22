# BUG-229 — Explorar muestra sus propias publicaciones de comunidades públicas que ya ha dejado

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/recommendation
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-22, bug hunt de búsqueda y Explorar (lectura de código)

## Dónde
`backend/.../recommendation/ExploreRecommendationRepository.java` (rama `p.community_id IS NOT NULL`: no tiene `p.author_id <> :user`, que solo está en la rama de perfil) y `post/repository/PostQueryRepository.java` (`IN_HOME_FEED` solo excluye propias en publicaciones de perfil).

## Qué pasa
Explorar debe ser «lo que no es suyo». Si ella publicó en una comunidad pública y luego salió de ella (salir no borra sus publicaciones), esas publicaciones entran como candidatas (ya no es miembra, la comunidad es pública) y salen en su mosaico de Explorar, con sus propios likes en el score.

## Cómo reproducir
Publicar una foto en una comunidad pública, salir de la comunidad, abrir Buscar sin texto: aparece su foto.

## Arreglo propuesto
Añadir `AND p.author_id <> :user` fuera del `OR` de la CTE `recent` (aplica a ambas ramas) y un test en la IT de Explorar.

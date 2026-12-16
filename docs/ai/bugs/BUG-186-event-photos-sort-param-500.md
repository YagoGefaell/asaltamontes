# BUG-186 — GET /photos acepta `sort` arbitrario sobre una consulta con ORDER BY fijo

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, lectura de código (bug hunt de fotos de quedada y tarjeta de recuerdo)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/event/controller/EventPhotoController.java` (`getPhotos`, `@PageableDefault(size = 20)`) y `EventPhotoRepository.findGallery`

## Qué pasa
El controlador pasa el `Pageable` tal cual a una consulta JPQL con proyección de constructor y `ORDER BY ph.createdAt DESC, ph.id DESC` fijo. Spring Data añade el `sort` de la petición a esa consulta: `?sort=loquesea` (propiedad inexistente en la proyección/entidad) puede terminar en 500 y `?sort=createdAt,asc` se mezcla con el orden fijo. Mismo patrón que BUG-012.

## Cómo reproducir
`GET /api/events/{id}/photos?sort=noexiste` como asistente. Verificar con un test MockMvc (esperado 400 o ignorar el sort; probable 500).

## Arreglo propuesto
Construir `PageRequest.of(page, min(size, MAX))` sin sort en el servicio (como `EventService.search`) o declarar el listado sin `Sort`.

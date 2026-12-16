# BUG-179 — Crear una comunidad no vuelve a validar el nombre tras normalizarlo (nombre vacío o de más de 100)

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; falta reproducirlo con test)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-16, bug-hunt de `community` (lectura de código)

## Dónde
`community/service/CommunityService.java` (`create`, la línea `String name = SlugGenerator.normalizeName(request.name())`), `community/dto/CreateCommunityDto.java` (`@NotBlank`, `@Size(max = 100)`) y `CommunityModerationService.update` (rama `name`, `requiredText(body, "name", NAME_MAX)`).

## Qué pasa
`@NotBlank` y `@Size(max = 100)` se evalúan sobre el texto crudo, pero desde BUG-157 `normalizeName` quita los caracteres `\p{Cf}` y pliega a NFKC, y `create` guarda el resultado sin volver a comprobarlo:

1. **Nombre vacío.** `"​​​"` (espacios de anchura cero) no es blanco para Bean Validation, pero normalizado es `""`. `create` lo guarda: comunidad con `name = ""` y slug `comunidad` (el fallback de `slugify`). `update` sí comprueba `name.isBlank()` y `renameByAdmin` también; `create` es el único camino sin esa comprobación.
2. **Nombre de más de 100 caracteres.** NFKC expande (`"㍿"` pasa a 4 caracteres, `"…"` a 3, `"ﬃ"` a 3). 100 caracteres crudos pueden ser 300 normalizados; `communities.name` es `varchar(100)`, así que el INSERT falla. `GlobalExceptionHandler` lo traduce a un 409 «La operación entra en conflicto con datos existentes», un mensaje que no dice nada de la causa. En `update` pasa igual (`requiredText` mide antes de normalizar). `ZoneService.normalizedName` ya documenta y resuelve exactamente este caso para las zonas.

## Cómo reproducir
1. `POST /api/communities` con `name: "​​"` y un `place` válido: 201 con `name: ""`.
2. `POST /api/communities` con `name` = 100 veces `"…"`: 409 genérico.
3. `PATCH /api/communities/{slug}` con el mismo nombre largo: 409 genérico.

## Arreglo propuesto
Tras normalizar en `create` y en `update`, aplicar las mismas comprobaciones que `renameByAdmin` (vacío -> 400 «El nombre de la comunidad es obligatorio»; más de `NAME_MAX` -> 400 con el mensaje de longitud). Mejor extraer un `SlugGenerator.requireValidName(raw)` que usen los tres sitios. Tests: nombre solo de caracteres invisibles y nombre que se expande por NFKC, en creación y en edición.

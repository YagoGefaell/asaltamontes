# BUG-196 — `GET /api/users/search?sort=` ordena por cualquier campo de la cuenta (email, hash, teléfono...)

- **Estado:** resuelto
- **Severidad:** alta
- **Confianza:** confirmado (test MockMvc temporal, descartado después)
- **Área:** backend/user
- **Tarea que lo resuelve:** PR #514 (`fix/BUG-196-user-search-sort-whitelist`)
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/user/controller/UserController.java:81-92` (`getUsers`, `@PageableDefault(size = 20, sort = "username") Pageable`), que pasa el `Pageable` tal cual a `UserAccountRepository.searchUsersByUsername` y `searchAllUsers` (JPQL con alias `u`, líneas 19-70).

## Qué pasa
Spring Data añade el `sort` de la petición al JPQL sobre `UserAccount u`. Cualquier propiedad válida de la entidad o de `profile` se acepta y ordena: `email`, `passwordHash`, `profile.birthDate`, `profile.phoneNumber`, `role`, `accountType`... Solo las inexistentes dan 400. El resultado no muestra el campo, pero el **orden** sí lo revela, y es un oráculo: una usuaria cualquiera ordena por `email` y compara dónde cae una cuenta suya con email elegido por ella (o cualquiera con el orden de las demás), y con ello reconstruye emails, teléfonos o fechas de nacimiento ajenos por búsqueda binaria. El mismo patrón en `/api/users/following` y `/followers` ya responde 400 porque su JPQL lleva `ORDER BY` fijo con otro alias; solo falla en el buscador (que no usa `SortWhitelist`, T14).

## Cómo reproducir
Con dos usuarias de emails distintos: `GET /api/users/search?sort=email,asc` y `sort=email,desc` devuelven 200 con el orden invertido; `sort=passwordHash`, `sort=profile.birthDate`, `sort=profile.phoneNumber`, `sort=role` también 200. `sort=bogus` da 400. (Comprobado con un IT temporal; `sort=email` etc. en `/following` y `/followers` dan 400.)

## Arreglo propuesto
Pasar el `Pageable` por `SortWhitelist` (solo `username`, como hoy) o construir `PageRequest.of(page, min(size, 50))` sin `Sort` y dejar un `ORDER BY` fijo en las dos consultas. Test: `sort=email` no altera el orden (o da 400). Revisar el resto de controladores que reciben `Pageable` hacia JPQL sobre entidades con datos privados.

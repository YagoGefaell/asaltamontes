# BUG-117 — El log de `DataIntegrityViolationException` incluye los valores de la fila (username, email)

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/common
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-09, `security-reviewer` sobre la PR #284 (BUG-112)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/common/exceptions/GlobalExceptionHandler.java` (handler de `DataIntegrityViolationException`, ~línea 237)

## Qué pasa
Se registra `getMostSpecificCause().getMessage()`. En PostgreSQL ese mensaje trae `Key (columna)=(valor)`, es decir, el username o el email que chocó con un índice único. Son datos personales en el log. Se alcanza, por ejemplo, con dos altas simultáneas con el mismo username (en `/auth/register` y en `/auth/google/complete`): la transacción hace rollback y la respuesta es 409, pero el log guarda el valor.

## Cómo reproducir
Dos peticiones simultáneas de alta con el mismo username y emails distintos; mirar el log del backend.

## Arreglo propuesto
Registrar solo el nombre de la restricción (`ConstraintViolationException.getConstraintName()`), no el mensaje del driver. Test que compruebe que el log no contiene el valor.

Relacionado (UX, misma causa): el 409 por esa carrera llega a `RegisterFromGoogle` y muestra «Ya existe una cuenta con este email», que no es lo que ha pasado. Se resuelve devolviendo `errors.username` en ese 409.

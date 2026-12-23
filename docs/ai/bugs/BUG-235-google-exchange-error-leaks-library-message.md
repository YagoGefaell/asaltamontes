# BUG-235 — El 401 del intercambio de código con Google enseña el mensaje de la librería

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/auth
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-23, `security-reviewer` en la revisión de T131c parte 2

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/google/GoogleAuthService.java:38`

## Qué pasa
Si falla el intercambio del código con Google, la respuesta 401 lleva «Error al realizar el intercambio de código con Google: » seguido de `e.getMessage()` de la librería de Google. Ese texto es técnico, va en inglés aunque la app esté en español y puede contener detalles internos de la llamada (URL, códigos de error del proveedor). Ya pasaba antes de T131c, que solo ha cambiado de dónde sale el texto (clave `auth.google.exchangeFailed`, con el mensaje como argumento).

## Cómo reproducir
Llamar al intercambio con un código caducado o inventado: el `detail` del 401 termina con el mensaje de la excepción de la librería.

## Arreglo propuesto
Texto fijo para la usuaria (p. ej. «No se ha podido completar el acceso con Google. Vuelve a intentarlo») y el detalle de la excepción solo en el log (`log.warn`). Test: el `detail` no contiene el mensaje de la excepción.

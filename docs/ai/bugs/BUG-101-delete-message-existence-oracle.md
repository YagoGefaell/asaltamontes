# BUG-101 — Borrar un mensaje ajeno revela si ese mensaje existe

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/message
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; puede ir junto con BUG-100)
- **Detectado:** 2026-11-05, revisión de seguridad (`security-reviewer`) de #227 (T29ad, D-030)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/message/service/MessageService.java` (`deleteMessage`, búsqueda del mensaje antes de la comprobación de permisos).

## Qué pasa
Antes de T29ad, quien no era moderadora recibía siempre 403 en un chat que no es de comunidad. Ahora el mensaje se busca primero: un `messageId` que no existe en el chat da 404, y uno que existe y es de otra persona da 403. En un grupo con el historial oculto para las que llegan después (`historyStart`), una recién llegada podría confirmar que existe un mensaje anterior a su entrada.

El riesgo práctico es mínimo. Hace falta conocer de antemano el `publicId`, un UUID v7 con unos 74 bits aleatorios, y esos ids ya llegan en los avisos de borrado.

## Cómo reproducir
IT: en un grupo, A envía M. B entra después, con el historial oculto. `DELETE` de M por B devuelve 403, y `DELETE` de un UUID inexistente devuelve 404.

## Arreglo propuesto
Si no es la autora ni moderadora, o si el mensaje es anterior a su `historyStart`, responder lo mismo que para un mensaje inexistente (404).

# BUG-104 — El cursor de las recomendaciones deja leer la puntuación exacta de cada sugerencia

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/recommendation
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; puede ir con T32h)
- **Detectado:** 2026-11-05, revisión de seguridad (`security-reviewer`) de T32f

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/recommendation/ScoreCursor.java`

## Qué pasa
El cursor opaco es solo base64 de `ru|score|username`, sin cifrar ni firmar. Basta pedir las recomendaciones con `limit=1`, decodificar cada cursor y leer la puntuación exacta de cada tarjeta. Los pesos se conocen, así que se pueden aislar señales de otras personas. Por ejemplo, saber si una cuenta con perfil privado es de la misma ciudad, o, con T32f, cuántas quedadas comparte con ella.

## Arreglo propuesto
Que el cursor sea opaco de verdad (cifrado o firmado con HMAC, como `MediaUrlSigner`) o redondear la puntuación que viaja en él. Test: el cursor no se puede decodificar en una puntuación legible.

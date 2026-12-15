# BUG-167 — El limpiador del RateLimiter recorre todo el mapa en cada petición cuando hay más de 10 000 ventanas vivas

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/infrastructure
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-10, revisión de seguridad de T69a (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/infrastructure/ratelimit/RateLimiter.java:37-39`

## Qué pasa
`tryAcquire` ejecuta `windows.values().removeIf(...)` siempre que el mapa pasa de 10 000 entradas. Si esas entradas siguen vivas (ventanas de una hora o un día con miles de usuarias activas), no se libera nada y **cada** llamada de cualquier limitador de la app recorre el mapa entero (O(n) por petición). En la demo no se nota. Con miles de usuarias concurrentes (objetivo a largo plazo) sí. T69a añade claves propias (tope por minuto y deduplicación de 30 min), así que el umbral se alcanza antes.

## Cómo reproducir
Test unitario con un `Clock` fijo: crear 10 001 claves con ventana de 1 h y medir (o contar con un espía) cuántas veces se recorre el mapa en las siguientes llamadas.

## Arreglo propuesto
Limpiar como mucho una vez por intervalo (p. ej. guardar `lastCleanup` y limpiar si han pasado ≥ 30 s), o pasar a una caché con expiración (Caffeine). Mantener el comportamiento de los límites.

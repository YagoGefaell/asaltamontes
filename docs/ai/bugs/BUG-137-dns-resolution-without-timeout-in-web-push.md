# BUG-137 — La resolución DNS del Web Push no tiene timeout propio

- **Estado:** resuelto (PR fix/push-135-137)
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend (push)
- **Tarea que lo resuelve:** ninguna
- **Detectado:** 2026-11-17, T42b

## Dónde
`WebPushSender.publicAddressOf` (`InetAddress::getAllByName`).

## Qué pasa
Un resolver lento o caído bloquea un hilo del pool de push (2–4) durante el timeout del sistema, fuera del presupuesto de envío.

## Arreglo propuesto
Resolver en un `Future` con `get(timeout)` (p. ej. 3 s) o con un resolver con caché.

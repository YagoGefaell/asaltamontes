# BUG-136 — Con más de 5000 dispositivos en un despacho, siempre quedan fuera los de id mayor

- **Estado:** resuelto (PR fix/push-135-137)
- **Severidad:** baja (disponibilidad; no se alcanza con la demo)
- **Confianza:** confirmado (lectura de código)
- **Área:** backend (push)
- **Tarea que lo resuelve:** ninguna
- **Detectado:** 2026-11-17, T42b

## Dónde
`PushDeviceRepository.findEligibleByConversation` / `findEligibleByUserIds` (`ORDER BY d.id LIMIT :max`) y `PushDispatcher.MAX_DEVICES_PER_DISPATCH`.

## Qué pasa
En una comunidad con más de 5000 dispositivos registrados, cada mensaje deja fuera siempre a los mismos (los de id mayor). Además el envío es secuencial con presupuesto de 60 s.

## Arreglo propuesto
Procesar en lotes por keyset (`d.id > :last`) con envío en paralelo acotado, o rotar el orden.

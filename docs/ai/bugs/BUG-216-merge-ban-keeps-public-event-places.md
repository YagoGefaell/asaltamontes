# BUG-216 — Fusionar traslada una expulsión sin sacar a la expulsada de las quedadas públicas de la conservada

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/BUG-216-merge-ban-withdraw`)
- **Detectado:** 2026-12-21, lectura de código (bug hunt de métricas, fusión y capitanas)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/community/service/CommunityMergeService.java:91-95` y `:154`

## Qué pasa
La lista `excluded`, a la que se retira de las quedadas de la conservada, solo incluye a las expulsadas **por la conservada**. Quien está expulsada de la absorbida y no tiene fila en la conservada pasa a ella como `BANNED` (`moveMembers`), pero conserva su plaza, su hueco en la lista de espera y el chat de las quedadas públicas de la conservada a las que se había apuntado sin ser miembro. Una expulsión desde la app sí la sacaría (BUG-160, D-078).

## Cómo reproducir
1. Ana está expulsada de B y no es miembro de A.
2. Ana se apunta a una quedada pública de A.
3. La administración fusiona B en A.
4. Ana queda expulsada de A y sigue en la quedada y en su chat.

## Arreglo propuesto
Antes de mover las filas, añadir a la lista de retirada las `BANNED` de la absorbida sin fila en la conservada (no a las que sí son miembros de la conservada, que siguen), y llamar a `withdrawFromCommunityEvents(keep, userId, true)` también para ellas. Test en el IT de fusión.

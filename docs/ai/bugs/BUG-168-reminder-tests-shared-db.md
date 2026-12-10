# BUG-168 — Los tests de recordatorios de `EventChatIT` fallan según el orden de ejecución

- **Estado:** resuelto
- **Severidad:** baja (solo tests; bloquea la CI de PRs que no tocan nada relacionado)
- **Confianza:** confirmado
- **Área:** backend, tests de quedadas
- **Encontrado en:** CI de #450 (2026-12-10)

## Descripción
`EventReminderJob.run` reclama **todas** las quedadas de la BD que están en la ventana de 24 h o de 2 h. La BD de los tests de integración la comparten todas las clases (`AbstractIntegrationTest`). `remindersAreSentOnceTo24hAnd2hBefore_onlyToThoseGoing` y `anEventCreatedSoon_doesNotGetTheTwentyFourHourReminder_andAMovedOneGetsThemAgain` comprueban el **número exacto** que devuelve el job. Si otra clase se ejecuta antes y deja quedadas en esas ventanas, el número no cuadra.

## Cómo se reproduce
CI de #450 (rama solo de documentación): `EventChatIT.java:277`, `expected: 0 but was: 10`. El mismo código pasó minutos antes en otra rama: depende del orden de las clases.

## Arreglo
Antes de cada uno de esos tests, una ejecución del job reclama lo que hayan dejado otras clases (`drainRemindersOfOtherTests`). `EventMaybeIT` ya evita el problema comprobando solo su quedada.

Queda un caso residual muy improbable: una quedada de otra clase que entre en la ventana justo entre el vaciado y la comprobación (inicio a 24 h más unos segundos de cuando se creó).

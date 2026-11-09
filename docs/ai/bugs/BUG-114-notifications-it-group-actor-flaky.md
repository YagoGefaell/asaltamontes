# BUG-114 — `NotificationsIT.joiningAnEvent_…` falla de vez en cuando en la CI

- **Estado:** resuelto (PR `fix/BUG-114-notifications-it-order`, punto 1; el punto 2 queda como duda de producto)
- **Severidad:** baja (test intermitente)
- **Confianza:** probable
- **Área:** backend/notification (test)
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-09, CI de la PR #273 (BUG-101, no relacionada): `NotificationsIT.joiningAnEvent_notifiesTheOrganizer_withTheEventZone_andWaitlistFlag:121` esperaba como actora a `cris` y salió otra. Al relanzar el job, en verde.

## Dónde
`backend/src/test/java/.../notification/NotificationsIT.java:108-125`.

## Qué pasa
Desde T40c1, dos apuntadas a la misma quedada se pliegan en un grupo y el payload es el de «la última». Las notificaciones se crean de forma asíncrona (listeners): si la de `cris` se procesa antes que la de `bea`, la «última» es `bea` y el `assertThat(...actor.username).isEqualTo(cris)` falla. El test espera a `actorCount == 2` pero no al orden.

## Cómo reproducir
No reproducido en local. Probable bajo carga de CPU (runner lento) o ejecutando el test en bucle.

## Arreglo propuesto
1. En el test, esperar a que `join(bea)` haya terminado de notificar (`actorCount == 1`) antes de `join(cris)`, para fijar el orden.
2. Valorar si en producción importa que «la última» sea la de `created_at` más reciente y no la del orden de procesamiento (T40c1); si importa, ordenar por el momento de la acción, no por el de llegada.

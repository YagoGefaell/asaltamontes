# BUG-154 — Se puede salir de una quedada ya terminada, y eso sube a la lista de espera

- **Estado:** resuelto (PR `fix/BUG-154-leave-finished-event`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-02, `security-reviewer` de T79a (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/event/service/EventService.java`, `leave()`

## Qué pasa
`leave()` no mira si la quedada ya ha empezado o terminado. Una apuntada puede salir de una quedada pasada. La fila pasa a `CANCELLED`, `attendee_count` baja y `promoteFromWaitlist` mete en `GOING` a la primera de la lista de espera de una quedada que ya pasó. Esa persona recibe «¡Tienes plaza!» y además puede contestar «¿Fuiste?» (T79) sin haber tenido plaza.

T79a ya evita lo peor:
- quien sale deja de contar en «N fueron» (`countAttended` solo cuenta `GOING`);
- la organizadora solo marca a quien está en `GOING`.

Lo que no evita es la salida en sí ni la promoción.

## Cómo reproducir
1. Quedada con 2 plazas y una persona en lista de espera.
2. Pasada la hora de inicio, una de las apuntadas hace `POST /api/events/{id}/leave`: 200.
3. La de la lista de espera pasa a `GOING` y recibe `WAITLIST_PROMOTED`.

## Arreglo propuesto
En `leave()`, devolver 409 («La quedada ya ha empezado») cuando `!event.getStartsAt().isAfter(now)`, igual que `requireJoinable` para apuntarse. Antes, comprobar que ninguna pantalla del front ofrece «Salir» en una quedada empezada. Test: salir después del inicio da 409 y nadie sube de la lista de espera.

## Resolución
El front permite a propósito salir de una quedada **en curso** («Cancelar», «Salir», quitar «Puede que sí»), así que no se bloquea salir al empezar. En su lugar:
- una vez empezada, salir **no sube a nadie** de la lista de espera (`cancelAttendance`; vale también para expulsiones y bloqueos);
- una vez celebrada (ya se preguntó «¿Fuiste?») o terminada, salir da **409**, y la barra de acción ya no se muestra.

Test: `EventLeaveAfterStartIT` (falla sin el arreglo) y `EventActionBar`.

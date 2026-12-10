# T74 — Puesta en marcha inicial (T74a ya; T74b después)

- **Estado:** pendiente
- **Fase:** 0 / A (guía 2026-12-02) · **Área:** comunidades · **Prioridad:** alta · **Tipo:** reajuste (operativa)
- **Propuesta:** P11, P13, P1 · **Decisión:** D-061, D-069.3
- **Depende de:** T74a, nada; T74b, de T66 (fusión de Vigo), T75 (sello y renombrado por la administración) y T76 (roles desde el panel)
- **División (Yago, D-074.5):** **T74a ya**, operativa; **T74b** donde estaba T74 en el orden.
- **Ajuste (D-080):** los datos de la demo del VPS se borran antes del lanzamiento cerrado (T99), así que **todo esto se hace después del reinicio**. Lo que se haga antes se pierde. Las comunidades de zona las crean las coordinadoras y la administración las verifica (D-080.7).
- **Rama sugerida:** `docs/T74-launch-checklist` (solo la lista; los pasos los ejecuta Yago en producción)
- **Tamaño:** S

## Objetivo
Que la Fase A empiece con lo oficial reconocible: la cuenta de la asociación, las comunidades oficiales de Vigo y Madeira, sus coordinadoras y una quedada semanal oficial en Vigo para medir la puerta.

## T74a — Ya (operativa, sin esperar a ninguna tarea)
1. La dirección crea `@asaltamontesfemale` con «Continuar con Google» desde una cuenta de Google de la asociación con verificación en dos pasos; perfil de D-061.4.
2. Se publica en la app una **quedada semanal fija en Vigo** (a mano cada semana si hace falta; con «Duplicar» cuando exista T64b, con series cuando exista T80).
3. Mientras no exista T79, **la asistencia se apunta fuera de la app** (la organizadora lleva la cuenta). El hábito empieza ya; **la puerta A cuenta oficialmente desde que T79 está en producción**.

## T74b — Después (lo que sigue de la lista)
La lista de abajo, salvo los pasos 1 y 6, que ya cubre T74a.

## Lista completa (la ejecuta Yago con la dirección)
1. La dirección crea `@asaltamontesfemale` con «Continuar con Google» desde una cuenta de Google de la asociación **con verificación en dos pasos**. Perfil: nombre «Asaltamontes Female», logo, biografía y enlace de D-061.4. Distintivo de cuenta desde el panel (T77).
2. Fusión de Vigo (T66): se conserva «Vigo y alrededores ESP» y se renombra **desde el panel** a «Asaltamontes Vigo» (D-052.16, D-060.6).
3. Sello «Oficial Asaltamontes» a Asaltamontes Vigo y Asaltamontes Madeira; zona asignada (T82).
4. Propietaria: la cuenta de la asociación o una coordinadora designada (D-061.3). Coordinadoras como capitanas desde el panel (T76).
5. Texto de criterios y compromiso de coordinadora (lo redacta la dirección) enlazado desde la ficha (T76).
6. Primera quedada oficial semanal en Vigo, firmada por la comunidad: serie (T80) o, si T80 no está, **4 ocurrencias a mano con «Duplicar»** (T64b).
7. Consultas de comprobación (solo lectura) de `AUDITORIA.md` §3: propietarias y comunidades actuales.

## Criterios de aceptación
- [ ] Las dos comunidades se ven como «Oficial Asaltamontes», con zona y coordinadora.
- [ ] La cuenta de la asociación lleva el distintivo y su Google tiene la verificación en dos pasos.
- [ ] Hay 4 ocurrencias futuras de la quedada semanal oficial en Vigo.

## Notas
- Nada de esto se hace con SQL a mano: todo desde la app o el panel.

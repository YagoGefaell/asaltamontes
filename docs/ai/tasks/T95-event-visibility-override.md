# T95 — Visibilidad propia de una quedada que el ajuste no pisa

- **Estado:** hecho
- **Fase:** Q1 · **Área:** quedadas, privacidad · **Prioridad:** alta · **Tipo:** reajuste
- **Decisión:** D-076 (Yago al mergear #417)
- **Depende de:** T94
- **Rama:** `feat/T95-event-visibility-override`
- **Tamaño:** S–M (una PR; `security-reviewer`)

## Alcance
- **V53:** `events.visibility_custom` (por defecto `false`). Se marcan las existentes cuya visibilidad no coincide con su ajuste actual.
- **Crear:** con `customVisibility: true`, la `visibility` enviada se respeta aunque sea más abierta que el ajuste. Sin esa marca sigue la regla de T94: solo puede restringir, por compatibilidad con apps antiguas.
- **Editar:** `visibility` vuelve al PATCH y es elegida; `null` vuelve al ajuste.
- **Permisos:** abrir a todas una quedada de una comunidad «Solo miembros» solo las capitanas (403), salvo que la comunidad permita a cualquier miembro (`communities.members_open_events`, en V53; ajuste «Quién puede abrir una quedada a todas», solo la propietaria).
- **Cambiar el ajuste** (comunidad o usuaria) no toca las quedadas elegidas.
- **Detalle:** `customVisibility`.
- **Front:** «La ven: … · Cambiar» → chips para esta quedada y «Para todas, en Ajustes».

## Criterios de aceptación
- [x] Una usuaria con «Amigas» hace una quedada pública; cambiar su ajuste no la toca.
- [x] Una miembro restringe una quedada; que la propietaria abra el ajuste de la comunidad no la abre.
- [x] Una miembro no puede abrir una quedada de una comunidad «Solo miembros»; una capitana sí.
- [x] Una app antigua sigue sin poder ampliar el ajuste.

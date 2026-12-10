---
name: autopilot
description: Sesión autónoma larga en el servidor de casa. Encadena start-session → trabajo (tareas, bugs, revisiones, bug hunting) → registro, PR tras PR, hasta quedarse sin trabajo seguro, bloqueada o en el límite WIP. Úsalo cuando Yago dé vía libre para trabajar sin supervisión ("/autopilot").
---

# Autopilot

Yago te da libertad para trabajar sin supervisión. Eso **no** cambia las reglas: `CLAUDE.md`, `docs/ai/WORKFLOW.md` (incluido §10, servidor compartido con producción) y `docs/ai/DECISIONS.md` (sobre todo D-012, la arquitectura de Yago) siguen siendo obligatorios.

## Cómo se lanza: `/loop /autopilot`
En la Pi el autopilot corre dentro de `/loop` (modo sin intervalo): cada vez que terminas un turno, `/loop` te vuelve a despertar con `/autopilot`. Recomendado lanzarlo con **`/model sonnet`**: el orquestador solo elige, lanza y anota; el código lo hace el `implementer`, que corre con su propio modelo. Por eso:
- Al despertar, **retoma** con el **modo rápido** de `/start-session` (solo `gh pr list` + la cola de STATUS): lo que leíste en vueltas anteriores sigue en tu contexto. No repitas trabajo ni lecturas.
- Mientras quede trabajo que no dependa de la revisión de Yago, **no cierres el turno con un resumen**: sigue con la siguiente unidad.
- Cuando no quede trabajo así (WIP lleno sin alternativas, o esperando a Yago), haz `/end-session` y **para el bucle** con `ScheduleWakeup` `stop: true`. **Nada de `ScheduleWakeup` de espera, ni comprobar cada 20–30 min si Yago ha mergeado o comentado** (preferencia fija de Yago, D-025): él avisa cuándo seguir.
- `ScheduleWakeup` con `stop: true` también con los frenos de consumo o una parada obligatoria (abajo), siempre después de `/end-session`.
- Nadie espera a la CI (ni tú ni los agentes): push, **una** comprobación de `gh pr checks` y a lo siguiente. Las que queden en curso se miran en la siguiente vuelta.
- Si no estás dentro de `/loop` (lanzado a mano con `/autopilot`), aplica lo mismo dentro de un único turno: no lo cierres mientras quede trabajo.

## Bucle
0. **Antes de cada unidad de trabajo nueva**, comprueba los frenos de consumo (sección siguiente).
1. `/start-session` (sincronizar, leer STATUS y log, reconciliar con GitHub).
2. Elige el trabajo según WORKFLOW §8. En cada vuelta:
   - **Feedback de Yago** primero (`/address-review`).
   - **Orquestador mínimo**: tú no programas. Cada tarea o bug (y cada `/address-review` que implique cambios de código) va a un agente `implementer` (`isolation: worktree`) con el paquete de contexto de abajo. Tu contexto se reenvía entero en cada turno, así que debe quedarse pequeño: no leas código, diffs ni logs; con el informe del agente (5 líneas como máximo) basta para actualizar STATUS. Solo haces tú lo que es de documentación corta (STATUS, refinar una spec pequeña).
   - Tareas y bugs **de uno en uno** por defecto. Cada agente arranca de cero y vuelve a pagar la lectura de documentación, y dos a la vez compiten por la CPU de la Pi y van más lentos. Paraleliza (como mucho 2 con el agente `implementer`, `isolation: worktree`, y el segundo solo con los umbrales de WORKFLOW §10) solo si son tareas M/L independientes y sin UI.
   - **Al lanzar un agente, pásale un paquete de contexto** en el prompt, para que no repita lo que tú ya sabes: ID y ruta de `.ai/`; archivos clave que debe tocar o imitar; las decisiones aplicables, resumidas en una línea cada una con su número; los patrones de test afectados (`-Dtest=…`/`-Dit.test=…`); y si toca UI, qué pantalla sirve de modelo.
   - `security-reviewer` solo en PRs que toquen autenticación, permisos o datos personales (CLAUDE.md). Pásale el número de PR o la rama y las decisiones relevantes: ya corre con Sonnet y lee solo el diff.
   - **Recuento de PRs siempre en vivo**: Yago mergea mientras trabajas. Antes de empezar cada unidad de trabajo, y **siempre antes de decidir que el WIP está lleno o que no queda trabajo**, vuelve a consultar GitHub: `gh pr list --state open --author "@me" --json number,isDraft,title`. No uses el número que recuerdas ni el que pone STATUS. Si mientras tanto ha bajado del límite, sigue con código.
   - **Límite WIP** (4 PRs sin revisar, o el valor que Yago ponga en STATUS como `WIP: n`): si se alcanza, no abras más PRs de código. **Si STATUS contiene `WIP-FULL: stop`**, no hagas nada más: repite el recuento en vivo y, si sigue lleno, para (ver "Frenos de consumo"). Si no, haz en este orden: refinar las specs 🔍 de las siguientes tareas del roadmap (PR `docs/`), `/bug-hunt` de un área no revisada recientemente, o preparar trabajo apilado **solo** si su base está en PR y es claramente correcta.
3. Tras cada PR abierta: actualiza `.ai/STATUS.md` (checkpoint) antes de seguir.
4. Cada ~3 unidades de trabajo, o si el contexto crece mucho: añade una entrada intermedia a `.ai/SESSION_LOG.md`.
5. **No cierres el turno con un resumen mientras haya trabajo.** Tras abrir una PR, el siguiente paso es empezar la siguiente unidad, no informar a Yago: los informes van a STATUS y SESSION_LOG. Un mensaje final solo tiene sentido al parar (sección "Al terminar").
6. **Si lo siguiente de la cola está bloqueado** (depende de otra tarea, espera a Yago) **o es grande sin refinar**, no pares: coge la siguiente tarea desbloqueada del ROADMAP, divide la grande en sub-PRs refinando su spec (PR `docs/`) o haz `/bug-hunt`. "Lo siguiente está bloqueado" nunca es motivo de parada por sí solo.

## STATUS fiable
STATUS es lo que lees al despertar: si miente, eliges mal. En cada `/start-session`:
- La tabla "En revisión" contiene **exactamente** las PRs abiertas según `gh pr list` (quita las mergeadas o cerradas; añade las que falten).
- "Siguiente en la cola" se reescribe con lo que de verdad queda según el ROADMAP y el `Estado` de las specs en `origin/main` (no arrastres entradas de sesiones anteriores ya hechas).
- "Hecho recientemente": como mucho las **5** últimas entradas; el histórico vive en SESSION_LOG.

## Frenos de consumo (cuota del plan de Claude de Yago)
Yago quiere conservar cuota para otros usos (2026-10-21):
- **Freno manual**: si `.ai/STATUS.md` contiene una línea `AUTOPILOT: STOP` (en cualquier sitio), no empieces nada nuevo. Termina la unidad en curso hasta un punto seguro (commit + push, PR abierta o WIP anotado), ejecuta `/end-session` y para. Yago la quita cuando quiera reanudar.
- **Freno automático**: si en la sesión aparece cualquier aviso de que el uso **semanal** está en el 80 % o más (o "approaching weekly limit"), haz lo mismo: termina la unidad en curso, `/end-session` y para. Anota en STATUS `AUTOPILOT: STOP (cuota semanal ≥ 80 %, <fecha>)`.
- **WIP lleno con `WIP-FULL: stop`** en STATUS: al llenarse el WIP (tras el recuento en vivo), nada de specs, `/bug-hunt` ni trabajo apilado. `/end-session` y para. La línea se queda en STATUS: es una preferencia, no una parada de un día.
- No puedes leer tú el porcentaje exacto (`/usage` es un comando de Yago); no lo inventes ni lo estimes.
- Ante un aviso del límite de la ventana de horas (no el semanal), no hace falta parar: termina la unidad y continúa cuando se renueve.

## Paradas obligatorias (para y deja el motivo en STATUS → "Bloqueos")
- Una decisión que corresponde a Yago bloquea **todo** el trabajo disponible (las que bloquean solo una tarea se anotan y se pasa a otra).
- El deploy de `main` ha fallado o la app desplegada no responde → avísalo como bloqueo prioritario; no lo arregles tocando producción.
- Encuentras algo **crítico** de seguridad: regístralo, abre el hotfix si es pequeño y claro, y destácalo para Yago.
- No queda trabajo seguro: WIP lleno, specs refinadas, áreas recién revisadas. **Antes de parar por esto, repite el recuento en vivo** (ver arriba) y relee STATUS por si Yago ha respondido algo; para solo si sigue igual.
- Cualquier acción que requeriría saltarse una regla de permisos o de `settings.json`: no la intentes por otro camino.

## Nunca, aunque parezca razonable
- Merge, push a `main`, force push sin lease, borrar ramas remotas ajenas.
- Tocar contenedores, volúmenes, `.env` o datos del proyecto de producción.
- Reescribir o sustituir la autenticación u otras piezas de la arquitectura de Yago sin su OK (D-012).
- Instalar servicios en el sistema o cambiar la configuración del servidor fuera del repo.

## Al terminar
Solo al parar de verdad (freno de consumo o parada obligatoria): `/end-session` y, dentro de `/loop`, `ScheduleWakeup` con `stop: true`. El mensaje final para Yago debe ser corto y accionable: PRs listas para revisar (por orden de prioridad), bugs nuevos importantes y preguntas abiertas.

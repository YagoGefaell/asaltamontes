# T96 — Menos tokens y menos espera en el trabajo de los agentes

- **Estado:** hecho
- **Fase:** herramientas de trabajo (fuera del ROADMAP de producto)
- **Depende de:** —
- **Rama sugerida:** `chore/T96-token-diet`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
El autopilot gasta mucha cuota y tarda mucho: cada `implementer` ronda los 275k tokens y los 40 min; cada `security-reviewer`, unos 70k (Yago, 2026-12-10). Recortar lo que se paga sin aportar nada, sin relajar la Definition of Done.

## Contexto (medido el 2026-12-10)
- Cada agente arranca de cero y leía `DECISIONS.md` entero (96 KB, ~27k tokens), además de `WORKFLOW.md`, `CLAUDE.md` (que ya se carga solo) y `DESIGN.md` entero (38 KB) si había UI: ~40k tokens antes de tocar código. En el `security-reviewer`, `DECISIONS.md` era más de un tercio del total.
- Todos los agentes heredaban Opus.
- Cada vuelta de `/loop /autopilot` repetía el `start-session` completo (3 listados de PRs, STATUS, 3 entradas del log, ROADMAP).
- Verificación: `./mvnw verify` completo (~4,5 min de suites más compilación y Testcontainers) en cada iteración, `npm ci` siempre, logs completos en el contexto y espera a la CI con `gh pr checks --watch`.
- `/ui-review`: 3 capturas por ruta (antes y después) a escala 2.

## Alcance
- `docs/ai/DECISIONS-INDEX.md`: una línea por decisión, generado por `scripts/docs/decisions-index.sh` (~4,5k tokens). La CI (`validate-backend`) comprueba con `--check` que está al día.
- `do-task`: qué leer y qué no; tests afectados mientras se itera y la suite completa una vez; salida a `.ai/logs/` y solo los fallos; `npm ci` solo si cambia el lockfile; una comprobación de la CI sin esperar.
- `start-session`: modo rápido para las vueltas de `/loop`; solo la última entrada del log; ROADMAP con `grep`.
- `autopilot`: arranque en modo rápido; de uno en uno por defecto; paquete de contexto al lanzar un agente; nadie espera a la CI.
- Agentes: `security-reviewer` y `bug-hunter` con `model: sonnet`; el reviewer lee el diff y solo D-012/D-021 y las decisiones del tema. `implementer` sin lecturas duplicadas.
- `ui-review` y `ui-shots.mjs`: 390 px en claro y oscuro por defecto (`SHOTS_VIEWPORTS`), 360 px cuando hay riesgo de desborde; escala 1 (`SHOTS_SCALE`). En la PR las imágenes se ven a 220 px de ancho, así que no se pierde nada.
- `WORKFLOW.md` §6 y §10, `CLAUDE.md` (mapa de documentación).

## Fuera de alcance
- **Reutilizar el contenedor de Testcontainers** entre ejecuciones: descartado. Con worktrees en ramas que traen migraciones distintas con el mismo número, Flyway falla al validar; los datos se acumulan entre ejecuciones y `TestDataFactory.uniqueName` (nanoTime % 10⁶ + secuencia por JVM) puede repetirse entre ellas. Lo que se ahorra (unos segundos de arranque de Postgres) no compensa los fallos intermitentes.
- `implementer` con Sonnet: queda a decisión de Yago (se puede probar en tareas S/M con `model: sonnet` al lanzarlo).
- Partir `DECISIONS.md`, `DESIGN.md` o el brief en varios archivos.

## Criterios de aceptación
- [x] `scripts/docs/decisions-index.sh --check` sale con 0 con el índice generado y con 1 si `DECISIONS.md` cambia sin regenerarlo.
- [x] `SHOTS_VIEWPORTS` con un nombre desconocido falla con un mensaje claro; por defecto saca 2 capturas por ruta.
- [x] Ningún skill ni agente pide leer `DECISIONS.md` entero ni `CLAUDE.md` de nuevo.

## Notas y riesgos
- Medir en el siguiente autopilot los tokens por agente (mapa de agentes) y compararlos con los de arriba.
- Si los agentes con Sonnet bajan de calidad (falsos positivos o hallazgos que se escapan), se quita `model: sonnet` del agente.

---
name: do-task
description: Ejecuta de principio a fin una tarea del roadmap (Txx) o un bug (BUG-xxx) de Asaltamontes siguiendo el flujo de ramas y PRs. Úsalo con el ID como argumento, p. ej. "/do-task T09" o "/do-task BUG-006".
---

# Ejecutar una tarea o un bug

Argumento: `Txx`, `Txxa` (sub-PR) o `BUG-xxx`. Sin argumento: elige con `/start-session` §4.

## 0. Preparar
```bash
ROOT=$(git rev-parse --path-format=absolute --git-common-dir)/..; AI="$ROOT/.ai"
git -C "$ROOT" fetch --prune
```
- **Lee lo justo** (cada documento entero son miles de tokens que se pagan en cada agente):
  - La spec: `docs/ai/tasks/<ID>-*.md` o `docs/ai/bugs/<ID>-*.md`.
  - `docs/ai/WORKFLOW.md` solo si no lo has leído en esta sesión; para el resto de la tarea basta con este skill.
  - Decisiones: `docs/ai/DECISIONS-INDEX.md` (no `DECISIONS.md` entero). Abre solo las que cita la spec o las que el índice relaciona con lo que tocas: `grep -n -A12 '^## D-0NN' docs/ai/DECISIONS.md`. Las marcadas con ⚠ se leen enteras.
  - `CLAUDE.md` ya está cargado: no lo vuelvas a leer.
  - UI: `docs/ai/DESIGN-CHECKLIST.md` y, de `docs/ai/DESIGN.md` §4, solo la subsección de la pantalla que tocas (el comando está en la checklist). La guía entera, solo para diseñar una pantalla nueva.
  - Brief, guía de producto y ROADMAP: solo si la spec los cita o está sin refinar (🔍).
- Si te lanzan con un paquete de contexto (archivos, decisiones, comandos), confía en él y no repitas esas lecturas.
- Comprueba que las **dependencias** están mergeadas en `origin/main`. Si alguna está en PR abierta, apila (WORKFLOW §2). Si no existe, para y elige otra tarea.
- Comprueba en STATUS y en las PRs abiertas que nadie (otro agente) la tiene ya en curso.
- Rama y worktree (si no estás ya en un worktree aislado):
  `git -C "$ROOT" worktree add "$ROOT/../asaltamontes-wt/<rama>" -b <rama> origin/main` → trabaja en esa carpeta.
- Anota en `$AI/STATUS.md` → "En curso".

## Higiene de herramientas (todo el procedimiento)
Cada llamada a una herramienta vuelve a enviar el contexto entero: **menos turnos = menos tokens**.
- Agrupa en **una** llamada de Bash los comandos que no dependen entre sí (`git status && git diff --stat && …`), y las lecturas independientes en paralelo.
- Lee por tramos: `grep -n` para localizar y `Read` con `offset`/`limit`, o `sed -n 'a,bp'`. Un archivo entero solo si es corto o lo vas a reescribir.
- No vuelvas a leer un archivo para comprobar una edición que no ha dado error, ni el mismo archivo dos veces sin cambios.
- Limita siempre la salida (`| head`, `| tail -40`, `-q`, `--stat`, `--oneline`); los logs largos van a archivo (§4).
- Para buscar en muchos archivos, `grep -rn` con un patrón concreto, no listados ni lecturas de carpetas enteras.

## 1. Refinar (solo specs 🔍 o si la spec ha quedado desfasada)
Rellena la plantilla `docs/ai/templates/TASK.md` con lo que encuentres en el código **actual**: archivos concretos, alcance, criterios y tests. Si el alcance cambia de forma relevante respecto a lo planificado, o la tarea es `L`, divídela en sub-PRs (`T17a`, `T17b`…) y documéntalo en la spec. La spec refinada va en el primer commit de la PR.

## 2. Entender antes de tocar
- Lee los archivos de "Contexto" y sus tests.
- En bugs con confianza "probable": **escribe primero el test que lo reproduce**. Si no falla, el bug se cierra como `descartado (motivo)` en una PR `docs/` y se termina.

## 3. Implementar
- Commits pequeños en conventional commits (WORKFLOW §3), con la línea de co-autoría.
- Imita el estilo del código vecino. No hagas refactors fuera de alcance.
- ¿Encuentras otro bug? Regístralo (nuevo archivo `BUG-xxx`, siguiente número libre) **en esta misma PR solo como documento**, sin arreglarlo, y menciónalo en la descripción.
- Cambios de esquema → nueva migración Flyway.

## 4. Verificar (Definition of Done, WORKFLOW §6)
**Mientras desarrollas, ejecuta solo los tests afectados**; la suite completa, **una vez** al final, antes del push. Toda la salida va a un archivo y se leen **solo los fallos**: un log de Maven entero son decenas de miles de tokens.
```bash
LOG="$AI/logs/$(git branch --show-current | tr / -)"; mkdir -p "$(dirname "$LOG")"
# Iterando (backend): clases de test afectadas (patrones separados por comas)
(cd backend && ./mvnw -B -q verify -Dtest='Event*Test' -Dit.test='Event*IT' \
  -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false > "$LOG-be.log" 2>&1); echo "exit=$?"
# Iterando (frontend): solo los tests de la carpeta tocada
(cd frontend && npx vitest run src/features/events)
# Al final, una vez: suite completa
(cd backend && ./mvnw -B -q verify > "$LOG-be.log" 2>&1); echo "exit=$?"
(cd frontend && { [ node_modules/.package-lock.json -nt package-lock.json ] || npm ci; } \
  && npm run lint && npm test && npm run build) > "$LOG-fe.log" 2>&1; echo "exit=$?"
# Si exit≠0, lee solo lo que falla:
grep -E 'Tests run:.*(Failures|Errors): [1-9]|<<< (FAIL|ERR)|\[ERROR\]' "$LOG-be.log" | head -40
```
- `npm ci` solo si `package-lock.json` ha cambiado desde la última instalación (la línea de arriba lo comprueba).
- En la Pi, una sola suite completa a la vez (`pgrep -f surefire`). Mientras otra corre, sigue con lo que no compila.
- Pruebas manuales que tengan sentido (p. ej. levantar el stack y probar el flujo); anota los pasos para la sección "Cómo probarlo".
- Si cambia lo que se ve: **`/ui-review`** con las rutas tocadas (capturas antes/después en la PR). Sin capturas no está terminada.
- Autorrevisión del diff (`git diff origin/main...HEAD`) y, si está disponible, `/code-review`.
- Actualiza en el diff el `Estado` de la tarea a `hecho` y el de los bugs que cierra a `resuelto`, y también `docs/api-contract-v1.json`, `.env.example` y los READMEs si aplica.

## 5. PR
- Push: `git push -u origin <rama>`.
- Cuerpo según `docs/ai/templates/PR_BODY.md` → guárdalo en `$AI/pr-bodies/<rama>.md`.
- `gh pr create --base <main|rama-padre> --title "<conventional title> (<ID>)" --body-file "$AI/pr-bodies/<rama>.md"`.
  Sin `gh`: deja en STATUS el enlace `https://github.com/YagoGefaell/asaltamontes/compare/main...<rama>?expand=1`.
- **No esperes a la CI** (nada de `--watch` ni bucles de espera). Comprueba una sola vez `gh pr checks <N>` justo antes de terminar y anota el resultado en STATUS: verde → "En revisión"; en curso → "En revisión (CI pendiente)"; roja → arréglala ahora en la rama. La siguiente vuelta (`/start-session`) recoge las que quedaron pendientes.
- STATUS: mueve la tarea de "En curso" a "En revisión" con el número o enlace de la PR.

## 6. No esperar
Con la PR abierta, la tarea queda en manos de Yago. Vuelve a `/start-session` §4 para elegir lo siguiente (respetando el límite WIP).

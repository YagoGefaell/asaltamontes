# T100 — Menos tokens, segunda ronda: orquestador mínimo y documentos cortos

- **Estado:** hecho
- **Fase:** herramientas de trabajo (fuera del ROADMAP de producto)
- **Depende de:** T96
- **Rama sugerida:** `chore/T100-token-diet-2`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Después de T96, lo que más pesa es **turnos × tamaño del contexto**: cada llamada a una herramienta reenvía el contexto entero. El orquestador del autopilot llegaba a ~109k tokens y los releía en cada turno. Esta ronda mantiene pequeño su contexto, reduce los turnos de los agentes y acorta los documentos que se leen a menudo. Ninguna regla cambia: solo se reorganiza el texto.

## Alcance
- `autopilot`: interruptor `WIP-FULL: stop` en STATUS (con el WIP lleno para en vez de refinar specs o hacer bug hunting); orquestador mínimo (no programa; todo el código va a `implementer` con paquete de contexto; informes de 5 líneas como máximo); lanzarlo con `/model sonnet`. "Hecho recientemente" con 5 entradas.
- `do-task`: sección «Higiene de herramientas» (agrupar comandos, leer por tramos, no releer, limitar la salida).
- Agentes: `implementer` con `model: opus` fijo (si no, hereda el modelo del orquestador, que se lanza con Sonnet) y `tools:` explícitas (sin las de los conectores) y respuesta corta; también puede atender un `/address-review`. `bug-hunter` con `tools:` y `effort: medium`; `security-reviewer` con `effort: medium`.
- `DESIGN-CHECKLIST.md` (~3,7 KB): resumen de las reglas transversales de `DESIGN.md` §4 y §7 (17 KB). Para revisar o retocar: checklist + la subsección de §4 de la pantalla. La guía manda y se lee entera para pantallas nuevas.
- `ROADMAP.md` (34 → 18 KB): las fases anteriores al orden actual (Paso 0 a «Descubrimiento y confianza») pasan sin cambios a `ROADMAP-HISTORICO.md`. Lo que seguía abierto de ahí ya estaba en «Fuera de este orden», salvo T36, que se añade.
- `DECISIONS-INDEX.md`: resúmenes de 80 caracteres (17 → 13,5 KB).
- `end-session`: archivar las entradas de más de 14 días de `SESSION_LOG.md` en `SESSION_LOG-archivo.md` cuando pase de 30 KB.

## Fuera de alcance
- Desactivar conectores de claude.ai (Claude Docs, artifacts, easel) en el proyecto: es configuración de la cuenta de Yago (`/mcp`, medir antes con `/context`).

## Criterios de aceptación
- [x] Ninguna tarea abierta desaparece del ROADMAP activo.
- [x] `scripts/docs/decisions-index.sh --check` en verde.
- [x] La checklist apunta a `DESIGN.md` como fuente y da el comando para leer la subsección de una pantalla.

## Notas y riesgos
- Si `tools:` del `implementer` se queda corta para algo (p. ej. una herramienta diferida), se añade a la lista.
- Medir de nuevo en el siguiente autopilot (mapa de agentes y `/context`).

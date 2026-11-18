# BUG-133 — El registro revela el nombre de la cuenta STAFF y una persona puede ocuparlo antes del primer despliegue

- **Estado:** OK de Yago (2026-11-18): reservar el nombre de la cuenta STAFF en el registro con **el mismo mensaje** que un nombre no disponible; ni el registro ni la búsqueda deben dejar saber que existe.
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/auth
- **Tarea que lo resuelve:** ninguna
- **Detectado:** 2026-11-17, `security-reviewer` sobre T45a

## Dónde
`UserAccountRepository.existsByUsernameIgnoreCase` (usado por `UserValidator.validateUsername`) y `StaffAccountService.reconcile`.

## Qué pasa
- El registro responde «Username ya registrado» para el nombre de la cuenta STAFF: se puede sondear por fuerza bruta (con `INVITE_ONLY` el alcance es mínimo).
- Si una usuaria registra ese nombre antes del primer despliegue con las variables, el backend no arranca (por diseño: nunca se convierte una persona en STAFF) y hay que elegir otro nombre.

## Arreglo propuesto
Reservar el nombre en el registro con un mensaje igual al de un nombre inválido o ya cogido, o exigir un nombre poco predecible (ya recomendado en `PRODUCTION_SETUP.md`). Prioridad baja.

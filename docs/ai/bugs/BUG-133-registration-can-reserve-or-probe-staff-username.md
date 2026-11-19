# BUG-133 — El registro revela el nombre de la cuenta STAFF y una persona puede ocuparlo antes del primer despliegue

- **Estado:** resuelto (#349)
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

## Resolución
`ReservedUsernames` (`admin/staff/`) reserva `STAFF_ADMIN_USERNAME` desde la configuración, sin distinguir mayúsculas y aunque la cuenta aún no exista. `UserValidator` (registro, registro con Google y cambio de usuario en el perfil) lo trata como un nombre ya cogido (mismo mensaje «Username ya registrado» y mismo 409) y `UsernameGenerator` lo salta. La búsqueda ya excluía a la cuenta STAFF (T45a) y no existe ningún endpoint de comprobación de disponibilidad.

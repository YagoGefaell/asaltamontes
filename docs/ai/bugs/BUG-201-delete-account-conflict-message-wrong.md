# BUG-201 — El 409 al eliminar la cuenta dice «única administradora de una comunidad», pero el backend habla de la única administradora de la plataforma

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/auth
- **Tarea que lo resuelve:** PR `fix/BUG-199-201-202-account-security`
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
`frontend/src/pages/settings/DeleteAccount.jsx:18-19` y `DeleteAccountGoogleReturn.jsx:48-50`; backend `AccountDeletionService.java:85-89` («Eres la única administradora: nombra a otra antes de eliminar tu cuenta»).

## Qué pasa
El 409 solo se produce cuando la cuenta es la única `ADMIN` de la aplicación. Las comunidades no lo bloquean: pasan a otra moderadora o a la más antigua (`AccountPurgeService`). El texto manda a una administradora de plataforma a buscar una comunidad que no existe. Además, en `DeleteAccount` cualquier otro 409 (p. ej. `startGoogleReauth`) mostraría el mismo texto.

## Cómo reproducir
Con una única `ADMIN`, pedir el borrado: aparece «única administradora de una comunidad». Test de componente con 409.

## Arreglo propuesto
Mostrar el `detail` del servidor o un texto correcto («Eres la única administradora de la aplicación: nombra a otra antes de eliminar tu cuenta») y compartirlo entre ambas pantallas.

## Resolución
Texto compartido en `frontend/src/features/auth/utils/accountDeletion.js` («Eres la única administradora de la aplicación…»), usado por las dos pantallas; tests de componente con 409 en ambas.

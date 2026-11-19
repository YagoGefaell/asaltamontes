# BUG-141 — `users.last_connection` nunca se escribe y sale siempre vacía en la exportación

- **Estado:** resuelto (PR `fix/BUG-141-drop-last-connection-from-export`): fuera de la entidad y de la exportación; la columna se queda en la BD sin uso (borrarla, más adelante y con su migración, si Yago quiere)
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend (user)
- **Tarea que lo resuelve:** ninguna
- **Detectado:** 2026-11-17, T46a

## Dónde
`UserAccount.lastConnection` (columna `last_connection`, desde `V1__baseline.sql`) y `DataExportService.ACCOUNT_SQL` (`lastConnection`).

## Qué pasa
Ningún código escribe `last_connection`: es siempre `NULL`. La exportación de datos (T24d) la incluye como `lastConnection: null`, y la política de privacidad habla de «fecha de último acceso» como dato tratado. Desde T46a existe el dato real, `users.last_active_on` (fecha del último día de uso), que sí se exporta como `lastActiveOn`.

## Cómo reproducir
`SELECT COUNT(*) FROM users WHERE last_connection IS NOT NULL` devuelve 0 en cualquier entorno.

## Arreglo propuesto
Quitar `lastConnection` de la entidad y de la exportación y eliminar la columna con una migración (`/new-migration`), o dejar que `last_active_on` la sustituya. No tocar nada que toque el flujo de login (D-012).

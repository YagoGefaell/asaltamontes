# BUG-225 — `restore.sh --force` borra la base de datos antes de comprobar el volcado

- **Estado:** resuelto (PR `fix/bug-225-restore-validate-dump`)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** infra
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de infra (lectura de código)

## Dónde
`scripts/backup/restore.sh:17-24`

## Qué pasa
Con `--force` ejecuta `dropdb` primero y después `createdb` y `pg_restore`. No comprueba que el archivo exista, sea legible ni sea un volcado válido. Con una ruta mal escrita, un `.dump` truncado (`.partial` renombrado a mano) o un volcado de otra versión, la base viva ya está borrada cuando `pg_restore` falla, y queda vacía o a medias (`--exit-on-error` corta a mitad). Es el momento en que menos margen hay: se usa justo ante un desastre.

## Cómo reproducir
Con el backend parado: `docker compose exec backup /scripts/restore.sh /backups/daily/no-existe.dump asaltamontes --force` borra `asaltamontes` y falla después.

## Arreglo propuesto
Antes de `dropdb`: `[ -r "$dump" ]` y `pg_restore --list "$dump" >/dev/null`. Mejor aún, restaurar a una base temporal (`asaltamontes_restore`) y renombrarla (`ALTER DATABASE ... RENAME`) solo si todo fue bien. Añadir caso al test de `scripts/backup/test`.

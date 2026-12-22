# BUG-224 — El compose no pasa al backend varias variables que `.env.example` documenta

- **Estado:** resuelto (compose pasa las cinco con los defaults literales de la app; comprobación en `scripts/ci/check-compose-env.sh`, falta engancharla en `ci.yml`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** infra
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de infra (lectura de código)

## Dónde
`docker-compose.yml` (bloque `backend.environment`, ~líneas 60-125); `.env.example` (`MEDIA_CLEANUP_CRON`, `MEDIA_ORPHAN_GRACE_PERIOD`, `MEDIA_MAX_BYTES_PER_USER`); `backend/src/main/resources/application.properties:46-47` (`MAIL_STARTTLS`, `MAIL_SSL`)

## Qué pasa
El contenedor solo recibe las variables listadas en `environment:`. Estas cinco las lee la app y `.env.example` documenta las tres primeras, pero el compose no las pasa: ponerlas en `.env` no hace nada, sin aviso. Consecuencias: no se puede cambiar la cuota de imágenes por usuaria ni la limpieza de huérfanas, y con `MAIL_SSL=true` (puerto 465, TLS implícito) el correo no se puede configurar.

## Cómo reproducir
`MEDIA_MAX_BYTES_PER_USER=1MB` en `.env`, `docker compose config | grep MEDIA_MAX`: no aparece.

## Arreglo propuesto
Añadir las cinco con `${VAR:-}` (vacío = valor por defecto de la app; comprobar que un valor vacío no rompe el binding de Spring, si no, usar el valor por defecto literal). Un test de CI que compare las `${...}` de `application*.properties` con el compose evitaría que vuelva a pasar.

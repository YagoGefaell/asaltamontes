# BUG-146 — La query string llega al log de acceso de nginx

- **Estado:** resuelto (PR `fix/BUG-146-api-query-in-access-log`)
- **Severidad:** baja
- **Confianza:** confirmado (formato `combined` por defecto, que escribe `$request`)
- **Área:** infra/frontend (nginx)
- **Detectado:** 2026-11-19, revisión de seguridad de #367

## Qué pasa
Salvo `/media/`, nginx usaba el formato por defecto, que escribe la petición completa con su query string. Ahí acaban:
- lo que escribe una administradora en la búsqueda, desde un bundle viejo que aún la mande como `?q=` (D-044);
- el `code` que Google devuelve en `/settings/delete-account/google-return?code=…`;
- los cursores.

## Arreglo
Un `log_format no_query` (`$uri` sin query, como el `media_private` de T23d) para todo el servidor. `scripts/test-nginx-pwa.sh` comprueba que ningún `log_format` escribe la query y que el servidor usa `no_query`. Además se arregla el script, que no montaba `realip.inc` y fallaba en `nginx -t` desde BUG-041.

## Para Yago
Los logs antiguos del VPS y de la Pi pueden contener búsquedas y codes de antes: conviene rotarlos o borrarlos.

# T47 — Imágenes construidas en CI y publicadas en GHCR; despliegue por versión

- **Estado:** hecho (T47a #338 y T47b #340 mergeadas; el VPS despliega por imagen con `deploy-public.sh`. Pendiente de Yago: `docker login ghcr.io` en la Pi, hasta entonces su deploy automático falla; seguimiento en #341)
- **Fase:** Siguiente bloque (2026-11-16): despliegue y escalado (D-042)
- **Depende de:** —
- **Rama sugerida:** `ci/T47a-build-push-images`, `ci/T47b-deploy-by-image`
- **Cierra bugs:** —
- **Tamaño:** M (dos PRs)
- **Origen:** Yago, 2026-11-16 (y la idea aparcada de «Perfeccionar el pipeline» del ROADMAP, 2026-10-21). Decisión en D-042.

## Objetivo
Que la Pi (staging) y el VPS (producción) ejecuten **exactamente la misma imagen**, identificada por versión, sin compilar en el servidor. Despliegue más rápido, vuelta atrás en un comando y la base para levantar varias réplicas o pasar a otro orquestador más adelante (T48).

## Contexto (2026-11-16)
- `docker-compose.yml`: `backend` y `frontend` con `build:` (sin `image:`); `db` con `postgres:17`.
- `.github/workflows/deploy.yml`: en el runner self-hosted de la Pi, `docker compose build` + `up -d --wait` + smoke test, en cada push a `main` (ignora `docs/**` y `*.md`).
- `scripts/deploy/deploy-public.sh`: despliegue manual en el VPS (Yago por SSH): `git pull`/checkout de `<tag-or-commit>`, copia de seguridad previa, build y `up`. Tiene tests en `scripts/deploy/test/`.
- `.github/workflows/release.yml`: calcula la versión semántica con `mathieudutour/github-tag-action` y crea el tag y la release en cada push a `main`.
- Todo es **arm64** (D-016, D-029).
- **Ojo, el frontend se configura al compilar:** `VITE_GOOGLE_CLIENT_ID`, `VITE_PWA_DISABLED` y `VITE_PWA_KILL_SWITCH` son `build args`. Una imagen única para la Pi y el VPS exige pasarlos **en tiempo de ejecución** (ver T47a).

## Refinado de T47a (2026-11-17)
- **El repo es privado** (`gh repo view`: PRIVATE), no público como suponía la spec. Consecuencias: (1) los paquetes de GHCR nacen **privados**; para que la Pi y el VPS hagan `pull` sin credenciales, Yago debe hacerlos públicos una vez en GitHub (o usar `docker login ghcr.io` con un token `read:packages`); (2) los runners arm64 alojados por GitHub no son gratis en repos privados: los minutos se facturan/consumen de la cuota. Se mantiene `ubuntu-24.04-arm` (sin QEMU, no carga la Pi); plan B, `runs-on: self-hosted` (la Pi, más lento y compite con producción).
- **Estructura:** `images.yml` (reutilizable, `workflow_call`) + trabajo `publish-images` en `release.yml`, que lo llama tras calcular la versión. Así la versión del tag y la de la imagen son la misma, y `packages: write` solo existe en ese trabajo. En `pull_request` el mismo `images.yml` construye con `push: false`, sin login y con token de solo lectura.
- **Docs-only:** `release.yml` crea un tag en cada push a `main` (también de solo docs), así que se construyen imágenes en cada uno; la caché de capas (`type=gha`) hace que sea casi gratis.
- **Configuración en runtime:** `GOOGLE_CLIENT_ID` y los dos flags de PWA. El front usa el valor de runtime si no está vacío y, si no, el de compilación (compatibilidad con los build args actuales). `PWA_DISABLED` se resuelve en el cliente (no registra el worker); `PWA_KILL_SWITCH` sustituye `sw.js` por un worker autodestructivo (`frontend/docker/sw-kill.js`) al arrancar. `VITE_API_URL` queda como build arg (vacío = mismo origen).
- **`docker-compose.yml` con `image:`** pasa a T47b (junto con `deploy.yml`): cambiarlo aquí alteraría el despliegue de producción en cada push a `main`.

## Alcance

### T47a — Construir y publicar
- Workflow nuevo (o trabajo nuevo en `release.yml`, justificar) que, tras calcular la versión, construye `backend` y `frontend` para **`linux/arm64`** y los publica en `ghcr.io/yagogefaell/asaltamontes-backend` y `-frontend` con dos etiquetas: la versión (`vX.Y.Z`) y el SHA corto. Sin `latest` (siempre se despliega una versión concreta).
  - Dónde se construye, a decidir al refinar: runner **`ubuntu-24.04-arm`** de GitHub (gratis en repos públicos, no carga la Pi) — recomendado — o el runner self-hosted de la Pi.
  - Caché de capas (`cache-from/to: type=gha`).
  - Permisos mínimos: `packages: write` solo en ese trabajo, con `GITHUB_TOKEN` (sin tokens personales).
  - Paquetes **públicos** (el repo ya lo es): la Pi y el VPS hacen `pull` sin credenciales. No contienen secretos: verificar que ninguna imagen lleva `.env` ni claves (añadir `.dockerignore` si falta algo).
- **Configuración del frontend en tiempo de ejecución:** el contenedor de nginx genera al arrancar un `/config.js` (o `env.js`) con las variables públicas (`GOOGLE_CLIENT_ID`, `PWA_DISABLED`, `PWA_KILL_SWITCH`) a partir del entorno, y el front lo lee en vez de `import.meta.env`. Con caché `no-store` para ese fichero y compatible con la CSP y el service worker (T26: el SW no debe cachearlo). Si al refinar se ve más sencillo, alternativa: dos imágenes de frontend etiquetadas por entorno; justificar.
- ~~`docker-compose.yml`: `image: ghcr.io/...:${APP_VERSION}`~~ → movido a T47b (ver «Refinado»). Debe **conservar `build:`** para desarrollo local.

### T47b — Desplegar por imagen
- `deploy.yml` (Pi): en lugar de `build`, espera a que existan las imágenes del commit (o se encadena con `workflow_run`) y hace `APP_VERSION=<sha> docker compose pull && up -d --wait`. Mantiene concurrencia, ajuste de límites de memoria (BUG-044) y smoke test.
- `deploy-public.sh` (VPS): recibe la versión (`vX.Y.Z`), hace `pull` de esas imágenes y `up`, con la copia de seguridad previa de siempre. **Vuelta atrás** = ejecutar con la versión anterior (las migraciones Flyway no se deshacen: el aviso del script se mantiene). Se sigue necesitando el clon del repo solo para el compose y los scripts. Actualizar sus tests (`scripts/deploy/test/`).
- Limpieza: quitar imágenes antiguas del servidor (dejar las 3 últimas versiones para poder volver atrás).
- README y `PRODUCTION_SETUP.md`: cómo desplegar una versión y cómo volver a la anterior.

## Criterios de aceptación
- [ ] Cada merge a `main` publica imágenes arm64 con la versión y el SHA; la Pi despliega esa imagen sin compilar.
- [ ] En el VPS, `deploy-public.sh v1.2.3` despliega esa versión y `deploy-public.sh v1.2.2` vuelve atrás.
- [ ] La misma imagen de frontend funciona en la Pi y en el VPS con distinta configuración.
- [ ] `docker compose build` en local sigue funcionando.
- [ ] Ningún secreto dentro de las imágenes.

## Tests requeridos
- Tests de `scripts/deploy/test/` actualizados (versión, vuelta atrás, `--dry-run`).
- Vitest de la lectura de configuración en tiempo de ejecución (con y sin `config.js`).
- `shellcheck` de los scripts tocados.

## Fuera de alcance
- Kubernetes/k3s y varias réplicas → T48 (D-042).
- Despliegue automático en el VPS: sigue siendo manual (D-029).

## Notas y riesgos
- Es CI/infra que va a producción con cada merge: probar el workflow en la rama (con `workflow_dispatch`) antes de pedir la revisión.
- Si GitHub cambia la gratuidad de los runners arm64, el plan B es construir en la Pi (más lento, carga la máquina de los agentes).

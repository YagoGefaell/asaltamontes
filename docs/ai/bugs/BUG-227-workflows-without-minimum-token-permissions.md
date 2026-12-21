# BUG-227 — Workflows sin `permissions` mínimos y acciones de terceros con escritura fijadas por etiqueta

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** infra
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de infra (lectura de código; el repo es público desde 2026-12-17)

## Dónde
`.github/workflows/ci.yml` (sin `permissions`), `.github/workflows/deploy.yml` (sin `permissions`; `actions/checkout` sin `persist-credentials: false` en el runner self-hosted), `.github/workflows/release.yml:25,31` (`mathieudutour/github-tag-action@v6.2` y `ncipollo/release-action@v1` con `contents: write`, fijadas por etiqueta)

## Qué pasa
Sin `permissions`, el `GITHUB_TOKEN` toma el valor por defecto del repo (si es "lectura y escritura", los jobs de CI y de deploy lo reciben con escritura). Lo revisado y que está bien: ningún workflow usa `pull_request_target`, el runner self-hosted solo se usa en `push` a `main` (un PR de fork nunca lo alcanza) y no hay `${{ }}` con títulos o ramas dentro de `run:`. Queda endurecimiento: el token de escritura se guarda en `.git/config` del workspace persistente de la Pi (`deploy.yml`) y dos acciones de terceros con `contents: write` se resuelven por etiqueta movible.

## Cómo reproducir
Ajustes del repo > Actions > Workflow permissions: si pone "Read and write", `ci.yml` y `deploy.yml` reciben token con escritura. Comprobable sin tocar nada.

## Arreglo propuesto
`permissions: contents: read` a nivel de workflow en `ci.yml` y `deploy.yml`, `persist-credentials: false` en sus checkouts, fijar por SHA las dos acciones de `release.yml` y poner el valor por defecto del repo en "solo lectura".

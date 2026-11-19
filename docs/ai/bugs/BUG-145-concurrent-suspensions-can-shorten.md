# BUG-145 — Dos suspensiones a la vez pueden acortar la que gana

- **Estado:** resuelto (PR `fix/BUG-145-concurrent-suspensions`)
- **Severidad:** baja
- **Confianza:** probable (lectura de código; lo encontró `security-reviewer` en #367)
- **Área:** backend/admin
- **Detectado:** 2026-11-19, revisión de seguridad de #367

## Dónde
`AdminReportService.suspend` y `requireSuspendable` (suspensión desde la denuncia y desde el detalle de usuaria).

## Qué pasa
La comprobación «ya está suspendida» se hacía sobre la entidad leída sin bloqueo. Si dos administradoras suspendían la misma cuenta casi a la vez (por ejemplo, una permanente y otra de 1 día), las dos pasaban la comprobación y ganaba la última en confirmarse: la permanente podía quedar en 1 día, con dos entradas en el log y sin ningún 409.

## Arreglo
Un único UPDATE condicional (`suspendIfNotSuspended`) que solo suspende si la cuenta no lo está. La segunda petición recibe 409 y su transacción se revierte, también el cierre de la denuncia.

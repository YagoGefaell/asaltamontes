# T99 — Puesta en marcha del lanzamiento: reinicio de producción, fase cerrada y apertura del 8M

- **Estado:** pendiente
- **Fase:** Lanzamiento (D-080) · **Área:** infra, operativa · **Prioridad:** alta · **Tipo:** operativa
- **Decisión:** D-080 (fechas, datos de la demo borrados, registro abierto el 8M)
- **Depende de:** T28 (pruebas de carga hechas antes del reinicio), T27d, T07c4
- **Rama sugerida:** `docs/T99-launch-runbook`
- **Tamaño:** S (lista y, si hace falta, un script; **lo ejecuta Yago en el VPS**: Claude no accede al VPS)

## Objetivo
Una lista paso a paso, en `PRODUCTION_SETUP.md`, para los dos hitos de D-080. Que el 21 de febrero producción empiece limpia y con las comunidades de zona en marcha, y que el 8 de marzo la apertura sea cambiar una variable y desplegar.

## Alcance
### A. Antes del lanzamiento cerrado (~21 feb)
1. **Avisar a las testers de la demo** de que se borran sus cuentas y su contenido, y de cuándo (texto corto; lo envía la dirección).
2. **Pruebas de carga (T28) hechas antes de este paso**, porque su semilla también se borra.
3. **Reinicio de datos:**
   - BD desde cero (Flyway aplica todas las migraciones) y volumen de imágenes vacío;
   - la cuenta de administración se vuelve a crear en el despliegue (T45);
   - comprobar que no queda ninguna cuenta ni imagen de la demo.

   Hace falta un script o receta reproducible, con copia previa, que **no toque** la configuración (`/etc/asaltamontes.env`) ni los certificados.
4. **Copias antiguas:** qué hacer con las copias externas (restic) que contienen datos de la demo. Se olvidan con la retención normal, o se purgan a mano si la política de privacidad lo exige. Documentarlo.
5. `TERMS_VERSION` y política de privacidad al día en este despliegue (T69b, D-074.7).
6. `REGISTRATION_MODE=INVITE_ONLY`.
7. **Puesta en marcha (T74, ahora después del reinicio):**
   - cuenta de la asociación con su ✓ (T77);
   - cada coordinadora entra con su código, crea la comunidad de su zona y pide la verificación; la administración la verifica (T33) y le asigna la zona (T82) (D-080.7);
   - quedada semanal de Vigo como serie (T80).
8. **Un código por coordinadora** desde el panel, con su nota (zona y nombre) y su número de usos, enviado como enlace (T98).
9. Checklist de salida de `PRODUCTION_SETUP.md` repasado.

### B. Del 21 de febrero al 8 de marzo
- Seguimiento diario (Sentry, monitor, panel). Los arreglos se despliegan con normalidad.
- Revisar con las coordinadoras qué les falta.

### C. Apertura (8 de marzo)
1. `REGISTRATION_MODE=OPEN` y desplegar. Comprobar que el registro sin código funciona y que los límites de cuentas sin verificar (T24) siguen activos.
2. Monitorizar el pico (lo que midió T28) y tener a mano la vuelta a la versión anterior (T07c2).

## Criterios de aceptación
- [ ] La lista está en `PRODUCTION_SETUP.md` y Yago la ha validado.
- [ ] El reinicio se ha probado antes en la Pi (staging) con el mismo script o receta.

## Notas y riesgos
- Lo que se cree en el VPS antes del reinicio (cuenta de la asociación, comunidades, quedadas) **se pierde**. T74a se rehace después.
- Nunca SQL a mano para poner en marcha comunidades o roles: todo desde la app o el panel (T74).

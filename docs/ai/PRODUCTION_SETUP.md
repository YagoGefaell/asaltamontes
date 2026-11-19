# Preparar el servidor público de la demo (VPS)

Checklist para Yago. Se hace una vez. La parte del repo la hacen las sub-PRs de [T07c](tasks/T07c-public-vps.md); aquí está lo que vive fuera del repo. Decisión: **D-029**.

El dominio está en **Dinahosting** (registro, DNS, web y correo de la asociación; caduca el 2027-07-07: comprobar que tenga la renovación automática activada). En los comandos, `<dominio>` es **`app.asaltamontesfemale.com`** (D-029) y `<ip>` la IP pública del VPS. `asaltamontesfemale.com` sigue siendo la web de la asociación: **no se toca ningún registro suyo**, solo se añaden los del subdominio `app`.

## 0. Qué necesitas y cuánto cuesta (orientativo, compruébalo al contratar)
| Qué | Dónde | Coste aprox. |
|---|---|---|
| VPS ARM64 4 vCPU / 8 GB / 80 GB | Hetzner Cloud **CAX21**, ubicación en Alemania o Finlandia. Si no hay stock de CAX en ninguna ubicación: **CX33** (x86, 4 vCPU / 8 GB); las imágenes del compose son multi-arquitectura, pero hay que comprobar `linux/amd64` en las nuevas | ~10,5 €/mes + IPv4 (~0,5 €) + IVA tras la subida de junio de 2026: confírmalo en el configurador |
| Copias externas cifradas | Hetzner Storage Box **BX11** (o Backblaze B2, región UE) | ~4 €/mes (B2: céntimos con este volumen) |
| Dominio | el tuyo | — |
| Correo | Resend, plan gratuito (3 000 correos/mes) | 0 € |

## 1. Clave SSH (en el portátil)
```bash
ssh-keygen -t ed25519 -C "yago@asaltamontes-vps" -f ~/.ssh/asaltamontes_vps
cat ~/.ssh/asaltamontes_vps.pub   # la pegarás en Hetzner
```

## 2. Crear el servidor (consola de Hetzner Cloud)
1. Proyecto nuevo `asaltamontes`.
2. **Add Server**: ubicación Falkenstein, Núremberg o Helsinki; imagen **Ubuntu 24.04**; tipo **Arm64 → CAX21**; IPv4 + IPv6; tu clave SSH del paso 1; nombre `asaltamontes-prod`.
3. **Firewalls → Create Firewall** y asígnaselo al servidor. Entrada: TCP 22, TCP 80, TCP 443 y UDP 443. Nada más.
   - Es el cortafuegos que manda: Docker se salta `ufw` con los puertos publicados, el de Hetzner está fuera de la máquina.
   - Si tienes IP fija en casa, limita el 22 a ella.
4. Opcional: **Backups** de Hetzner (+20 % del precio, imágenes diarias de todo el disco). No sustituyen a las copias externas cifradas de T07c3, pero ayudan a recuperar el servidor entero.

## 3. DNS
En el panel de Dinahosting: **Dominios → asaltamontesfemale.com → Zonas DNS**. Añade solo:
- Registro `A`, nombre `app` → la IPv4 del servidor.
- Registro `AAAA`, nombre `app` → la IPv6 del servidor.
- TTL bajo (300 s) mientras lo montas.

Si el dominio tiene registros `CAA` (`dig CAA asaltamontesfemale.com`), deben permitir `letsencrypt.org`; si no hay ninguno, no hace falta nada.

Comprueba con `dig +short <dominio>` que devuelve la IP antes de seguir con el certificado.

## 4. Primer acceso y endurecimiento
```bash
ssh -i ~/.ssh/asaltamontes_vps root@<ip>

# Usuario de trabajo (el tuyo para desplegar)
adduser deploy                      # pon una contraseña fuerte (solo para sudo)
usermod -aG sudo deploy
rsync --archive --chown=deploy:deploy ~/.ssh /home/deploy

# Sistema
apt update && apt full-upgrade -y
apt install -y unattended-upgrades git curl jq
dpkg-reconfigure -plow unattended-upgrades   # "Yes"
timedatectl set-timezone Europe/Madrid

# SSH solo con clave y sin root
cat > /etc/ssh/sshd_config.d/00-hardening.conf <<'EOF'
PermitRootLogin no
PasswordAuthentication no
KbdInteractiveAuthentication no
EOF
sshd -t && systemctl reload ssh
# sshd usa el primer valor que lee: el 00- gana a 50-cloud-init.conf. Debe decir "no" en las tres:
sshd -T | grep -E "permitrootlogin|passwordauthentication|kbdinteractiveauthentication"
```
**Antes de cerrar esta sesión**, abre otra terminal y comprueba que entras como `deploy`: `ssh -i ~/.ssh/asaltamontes_vps deploy@<ip>`. Si falla, todavía puedes arreglarlo desde la sesión de root.

Para comodidad, en el portátil (`~/.ssh/config`):
```
Host asaltamontes-vps
  HostName <ip>
  User deploy
  IdentityFile ~/.ssh/asaltamontes_vps
```

## 5. Docker
```bash
ssh asaltamontes-vps
curl -fsSL https://get.docker.com -o get-docker.sh   # léelo si quieres antes de ejecutarlo
sudo sh get-docker.sh
sudo usermod -aG docker deploy      # sal y vuelve a entrar para que tenga efecto
docker run --rm hello-world
```

## 6. Variables de la app (`/etc/asaltamontes.env`)
Crea el fichero con **secretos nuevos**, distintos de los de la Pi. La lista completa de variables está en `.env.example` y en el README (T07c1/T07c2 la completan).
```bash
openssl rand -base64 48   # úsalo para JWT_SECRET, DATABASE_PASSWORD, MEDIA_SIGNING_SECRET (uno distinto para cada una)
sudo nano /etc/asaltamontes.env
sudo chown deploy:deploy /etc/asaltamontes.env && sudo chmod 600 /etc/asaltamontes.env
```
Valores propios del servidor público:
```
APP_DOMAIN=<dominio>
ACME_EMAIL=<tu correo, para avisos de Let's Encrypt>
APP_BASE_URL=https://<dominio>
COOKIE_SECURE=true
REGISTRATION_MODE=INVITE_ONLY
SPRING_PROFILES_ACTIVE=prod
# Cuenta de administración oculta (T45a, D-041): tu acceso al panel, sin cuenta de persona
STAFF_ADMIN_USERNAME=<un nombre que no use nadie, p. ej. el que prefieras>
STAFF_ADMIN_PASSWORD=<al menos 16 caracteres: openssl rand -base64 24>
# Avisos push (T42b, opcional): sin las claves VAPID el push queda apagado y la app funciona igual. Genera el par UNA vez
# (no lo cambies después: las suscripciones de las usuarias dejarían de funcionar) con el comando del README ("Push notifications")
WEB_PUSH_VAPID_PUBLIC_KEY=<salida del comando>
WEB_PUSH_VAPID_PRIVATE_KEY=<salida del comando; secreto>
# El contacto debe ser REAL (T49c): el backend no arranca si no tiene forma de correo (name@dominio.tld) o de URL https, y avisa en el
# log si el dominio es de relleno (example.com, .test, .local...). Apple puede rechazar con 403 un contacto de relleno (a verificar)
WEB_PUSH_SUBJECT=mailto:<correo de contacto de la asociación>
# MAIL_* del paso 8 y GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET / GOOGLE_REAUTH_REDIRECT_URI del paso 7
```

## 7. Google (inicio de sesión)
En Google Cloud Console, en el mismo proyecto del cliente OAuth que usas ahora:
1. **APIs y servicios → Credenciales →** tu cliente web → **Orígenes de JavaScript autorizados**: añade `https://<dominio>`. En **URIs de redirección autorizadas** añade exactamente `https://<dominio>/settings/delete-account/google-return` (T24e: la usan las cuentas sin contraseña para confirmar que quieren borrar su cuenta, con un inicio de sesión de Google reciente) y pon esa misma URL en `GOOGLE_REAUTH_REDIRECT_URI` del `.env`. Sin esa variable, esas cuentas no pueden confirmar el borrado.
2. **Pantalla de consentimiento de OAuth**:
   - Pon el nombre y el logo de la app, el correo de soporte y las URLs de privacidad y términos (`https://<dominio>/legal/privacidad` y `/legal/terminos`).
   - Pulsa **Publicar la app**: en modo *Testing* solo entran las cuentas que añadas a mano.
   - Con los permisos básicos (correo, perfil) no hace falta la verificación de Google. Si añades logo, Google puede pedir una revisión de marca de unos días: hazlo con tiempo.

## 8. Correo (Resend)
1. Resend → **Domains → Add domain**: `app.asaltamontesfemale.com`. Enviar desde el subdominio deja intactos el SPF y el correo del dominio de la web.
2. Copia en tu DNS los registros que te da (SPF, DKIM y, si lo pide, MX de retorno) y espera a que salga **Verified**.
3. Recomendado: un registro `TXT` de DMARC en `_dmarc.app.asaltamontesfemale.com` con `v=DMARC1; p=none; rua=mailto:<tu correo>`.
4. **API Keys → Create** (solo permiso de envío) y en `/etc/asaltamontes.env`:
```
MAIL_HOST=smtp.resend.com
MAIL_PORT=587
MAIL_USER=resend
MAIL_PASSWORD=<API key>
MAIL_FROM=Asaltamontes Female <hola@app.asaltamontesfemale.com>
```

## 9. Clonar el repo en el VPS
No hay runner de GitHub en el VPS: el deploy lo lanzas tú (D-029). El repo es público, así que basta con clonarlo por HTTPS, sin credenciales:
```bash
ssh asaltamontes-vps
git clone https://github.com/YagoGefaell/asaltamontes.git ~/asaltamontes
```
La Pi sigue desplegando sola cada merge a `main` (staging): **no toques su runner**.

**Login a GHCR (una vez, en el VPS y en la Pi)**: el repo es privado, así que las imágenes (paquetes de GitHub) también. Necesitas un token con permiso `read:packages` (el que ya tienes sirve; si creas uno nuevo: GitHub, Settings, Developer settings, Personal access tokens (classic), solo `read:packages`). En cada máquina:
```bash
echo '<el token>' | docker login ghcr.io -u <tu usuario de GitHub> --password-stdin
```
En la Pi, hazlo con el **mismo usuario que ejecuta el runner** (`deploy.yml` usa su `~/.docker/config.json`). Docker guarda el token ahí (permisos 600); no lo pongas en el repo, en `/etc/asaltamontes.env` ni en los secretos de GitHub. Si caduca o lo revocas, el despliegue falla con «could not pull the images» (VPS) o tras esperar 25 minutos (Pi): repite el login.

## 10. Desplegar (la primera vez y cada vez que quieras subir cambios)
1. Prueba antes en la Pi (staging) lo que vas a subir. Después, en el VPS:
```bash
ssh asaltamontes-vps
cd ~/asaltamontes
scripts/deploy/deploy-public.sh --dry-run v1.2.3   # qué versión se desplegaría y qué haría
scripts/deploy/deploy-public.sh v1.2.3             # backup, pull de las imágenes, up, pruebas de humo
```
   Se despliega una **versión** (`vX.Y.Z`, la que ves en la pestaña Releases de GitHub), no código: las imágenes ya las ha construido la CI (T47). Sin argumento usa la versión más reciente. **Volver atrás** = ejecutarlo con la versión anterior (el propio script, si falla, te dice cuál). Antes de la primera vez necesitas el login a GHCR (sección 9).
   La primera vez, Caddy obtiene el certificado al arrancar (unos segundos). El script llega con T07c2; hasta entonces no despliegues.
2. Entra en `https://<dominio>` con `STAFF_ADMIN_USERNAME` y `STAFF_ADMIN_PASSWORD` (cuenta de administración oculta, T45a): el despliegue la crea al arrancar y solo sirve para el panel. Ya no hace falta registrar una cuenta de persona y subirla a `ADMIN` a mano.
   - **Cambiar la contraseña**: edita `STAFF_ADMIN_PASSWORD` en `/etc/asaltamontes.env` y vuelve a desplegar; se actualiza la contraseña y se cierran sus sesiones. Si el backend no arranca, mira el log: dice si la contraseña tiene menos de 16 caracteres, si el usuario no es válido o si ya es una cuenta de persona (nunca imprime la contraseña).
   - **Cambiar el usuario**: se crea la cuenta nueva y la antigua queda suspendida y sin sesiones de refresco automáticamente (no se borra). Los access tokens ya emitidos duran hasta caducar (15 min). Elige un nombre poco predecible: si una usuaria lo registrase antes del primer despliegue, el backend no arrancaría y tendrías que elegir otro.
3. Genera las invitaciones desde el panel de administración.
4. Comprueba la nota de `https://www.ssllabs.com/ssltest/` (objetivo: A o A+).

## 11. Copias externas (T07c3)
Cada noche a las 05:15 un timer de systemd sube una copia **cifrada** de los dumps y de las imágenes a la Storage Box con restic. Los detalles y la receta de restauración están en el README, en «Off-site copy (VPS, T07c3)». Sigue estos pasos una vez, después del primer despliegue:

1. **Contratar la Storage Box** BX11 en la consola de Hetzner, en la misma ubicación (UE) que el VPS. En sus ajustes, activa **SSH support** (si quieres, también *External reachability*: no hace falta, porque el VPS entra por SSH). Apunta el usuario (`uXXXXX`) y el host (`uXXXXX.your-storagebox.de`).
2. **Carpeta de configuración y clave SSH** (en el VPS, como `deploy`):
   ```bash
   sudo install -d -m 700 -o deploy -g deploy /etc/asaltamontes-offsite
   cd /etc/asaltamontes-offsite
   ssh-keygen -t ed25519 -N '' -C asaltamontes-offsite -f id_ed25519
   cat id_ed25519.pub | ssh -p 23 uXXXXX@uXXXXX.your-storagebox.de install-ssh-key   # pide la contraseña de la Storage Box esta vez
   ssh-keyscan -p 23 uXXXXX.your-storagebox.de > known_hosts
   ssh-keygen -lf known_hosts   # compara la huella con la que publica Hetzner en su documentación de la Storage Box
   ```
3. **Contraseña de restic**: `openssl rand -base64 48 > restic-password && chmod 600 restic-password`. Guárdala también **fuera del servidor**, en tu gestor de contraseñas: sin ella, las copias no se pueden recuperar (ni Hetzner ni nadie puede).
4. **`offsite.env`** (`chmod 600`):
   ```
   OFFSITE_REPOSITORY=sftp://uXXXXX@uXXXXX.your-storagebox.de:23/asaltamontes
   ```
   El resto tiene valores por defecto (retención 14 diarias / 8 semanales / 6 mensuales); la lista está en el README.
5. **Crear el repositorio**: `cd ~/asaltamontes && scripts/backup/offsite-sync.sh init`.
6. **Activar el timer**:
   ```bash
   sudo cp ~/asaltamontes/scripts/backup/systemd/asaltamontes-offsite.{service,timer} /etc/systemd/system/
   sudo systemctl daemon-reload
   sudo systemctl enable --now asaltamontes-offsite.timer
   sudo systemctl start asaltamontes-offsite.service      # primera copia ahora, sin esperar a la noche
   journalctl -u asaltamontes-offsite -n 50 --no-pager
   cat /var/lib/asaltamontes-offsite/status               # tiene que empezar por "ok"
   ```
7. **Restauración de prueba** desde la copia externa, en una BD temporal: sigue la receta del README («Restore from the off-site copy»). Apunta la fecha en la checklist de salida.
8. Al día siguiente, comprueba que la copia de la noche se ha hecho sola (`systemctl list-timers asaltamontes-offsite.timer` y el `status`). El aviso automático si falla se configura en la sección 12.

Si cambias los ficheros de las unidades en el repo (lo dirá la PR), vuelve a copiarlas y ejecuta `daemon-reload`.

## 12. Monitor externo (T27d)
Dos servicios gratuitos, cada uno con su cuenta (créalas con el correo de la asociación o con el tuyo, el que vayas a mirar):

| Qué vigila | Servicio | Cómo |
|---|---|---|
| La app, desde fuera: DNS, certificado, Caddy, nginx y backend | **UptimeRobot** (plan gratuito: comprobación cada 5 min) | Pide `https://<dominio>/actuator/health` y espera la palabra `UP` |
| La noche: dump diario + copia externa (y que el servidor siga vivo de madrugada) | **healthchecks.io** (plan gratuito, 20 comprobaciones) | El script de la copia externa le avisa al empezar, al acabar bien y al fallar. Si no llega nada, también salta |

**UptimeRobot** (https://uptimerobot.com):
1. Crea la cuenta y, en *Integrations & Team*, deja tu correo como contacto de alertas. Si quieres avisos en el móvil, instala la app de UptimeRobot e inicia sesión.
2. *New monitor*: tipo **Keyword**, URL `https://<dominio>/actuator/health`, palabra clave `UP`, avisar si **no existe** (*Keyword not exists*), intervalo **5 min**. Nombre: `Asaltamontes app`.
3. Activa también el aviso de caducidad del certificado SSL si tu plan lo ofrece (Caddy lo renueva solo; esto avisa si la renovación se atasca).
4. Prueba: `ssh asaltamontes-vps`, `cd ~/asaltamontes && docker compose --env-file /etc/asaltamontes.env -f docker-compose.yml -f docker-compose.public.yml stop backend`. En 5-10 min llega el aviso de caída (nginx responde 502). Después, `... start backend` y comprueba que llega el de recuperación. Hazlo con la demo cerrada, antes de invitar.

**healthchecks.io** (https://healthchecks.io):
1. Crea la cuenta (el proyecto que trae por defecto vale). En *Integrations*, el correo ya está; si quieres, añade Telegram.
2. *Add Check*: nombre `Asaltamontes copia nocturna`, horario tipo **Cron** `15 5 * * *`, zona horaria **Europe/Madrid**, gracia **3 horas** (la copia empieza entre las 05:15 y las 05:25 y puede tardar si hay muchas imágenes nuevas).
3. Copia su *Ping URL* (`https://hc-ping.com/<uuid>`) en `/etc/asaltamontes-offsite/offsite.env`:
   ```
   OFFSITE_PING_URL=https://hc-ping.com/<uuid>
   ```
   Es un secreto menor: quien la tenga puede marcar la copia como hecha. No la pegues en issues ni en PRs.
4. Prueba: `sudo systemctl start asaltamontes-offsite.service`. En la web del check aparece un *start* y después un *success*, con el resumen (instantánea, último dump y estado de la copia local de imágenes). Para ver un fallo, deja la ruta mal a propósito un momento (`OFFSITE_REPOSITORY=sftp://…:23/no-existe`), lanza el servicio, comprueba que el check pasa a *down* y que te llega el correo, y vuelve a ponerla bien.

**Qué hacer si salta un aviso**: README, «Monitoring (VPS, T27d)».

> **Imágenes en GHCR (T47a/T47b):** cada merge a `main` publica `asaltamontes-backend` y `asaltamontes-frontend` (arm64, etiquetas `vX.Y.Z` y SHA corto) y la Pi y el VPS las despliegan **sin compilar** (login a GHCR: sección 9). `GOOGLE_CLIENT_ID`, `PWA_DISABLED` y `PWA_KILL_SWITCH` ya se pueden leer en tiempo de ejecución por la imagen del frontend (README, «Container images in GHCR»).

## 13. La Pi como staging
La Pi sigue desplegando cada merge a `main`, como hasta ahora. Es el sitio donde ves los cambios antes de subirlos al VPS. Sus datos son de prueba y no se mezclan con los del VPS.

## 14. Papeles (fuera del repo)
- **Acuerdo de encargo del tratamiento con Hetzner** (DPA): se acepta online en la consola de Hetzner.
- **Acuerdo de encargo entre la asociación y tú** (D-028).
- La política de privacidad se actualiza en T07c4: Hetzner como encargado y el destino de las copias.

## 15. Diagnóstico de los avisos push (T49c)
Si a una usuaria no le llegan avisos, en este orden (todo desde el VPS; no hace falta tocar nada del código):
1. **Prueba desde la app**: Ajustes → Notificaciones → «Enviar aviso de prueba» junto al dispositivo. Devuelve el resultado real del servicio de avisos (aceptado, dispositivo caducado o rechazado con su código HTTP).
2. **Log del backend** (una línea por envío, sin datos personales):
   `docker logs backend_app 2>&1 | grep "Web Push result=" | tail -20`
   - `result=DELIVERED status=201`: el servicio de avisos lo aceptó; si no suena, el problema está en el móvil (permiso, modo concentración, app no instalada en la pantalla de inicio, service worker antiguo).
   - `result=FAILED status=403 host=push.apple.com reason=...`: Apple rechaza la identidad del servidor (`BadJwtToken`, `BadWebPushTopic`...). Revisa `WEB_PUSH_SUBJECT` (contacto real) y que las claves VAPID no se hayan cambiado.
   - `result=GONE status=410`: la suscripción caducó o la usuaria desinstaló la app; el dispositivo se borra solo y ella debe volver a activar los avisos.
   - `status=0`: no hubo respuesta (red, DNS).
   - Al arrancar: `Web Push is on` / `Web Push is off` y, si el contacto es de relleno, un aviso `WEB_PUSH_SUBJECT uses a placeholder domain`.
3. **Dispositivos registrados** (el endpoint y las claves NO se imprimen; solo plataforma y fechas):
   `docker exec -i asaltamontes-db-1 psql -U <usuario> -d <bd> -c "SELECT u.username, d.platform, d.label, d.created_at, d.last_used_at FROM push_devices d JOIN users u ON u.id = d.user_id ORDER BY d.last_used_at DESC LIMIT 20;"`
   (ajusta el nombre del contenedor con `docker ps`). Sin filas de esa usuaria: el navegador no llegó a registrar la suscripción.
4. **Métricas** (puerto 8081 solo desde el servidor): `docker exec backend_app curl -s localhost:8081/actuator/prometheus | grep asaltamontes_push`
   - `asaltamontes_push_sent_total{status,host}` / `asaltamontes_push_failed_total{status,host}` / `asaltamontes_push_devices_removed_total`: lo que se intentó y cómo respondió el servicio.
   - `asaltamontes_push_skipped_total{reason}`: avisos que NO se enviaron a propósito: `presence` (la usuaria tenía la app visible), `prefs` (apagó los avisos de chat), `throttle` (un aviso por chat de comunidad cada 5 min), `no_devices` (nadie con dispositivo registrado) y `disabled` (faltan las claves VAPID).
   Si `skipped` sube y `sent` no, el servidor decide no enviar; si `failed` sube, es el servicio de avisos.

## Checklist de salida (antes de invitar a la primera corredora)
- [ ] `https://<dominio>` con nota A/A+ en SSL Labs; `http://` redirige a `https://`.
- [ ] Login con correo y con Google desde el móvil; la cookie de refresh sale con `Secure`.
- [ ] Llega el correo de verificación y no cae en spam.
- [ ] No se puede registrar nadie sin código de invitación.
- [ ] Backup diario generado, copia externa hecha y **restauración probada desde ella**.
- [ ] Monitor externo activo (T27d, sección 12): caída de la app probada con el backend parado y fallo de la copia nocturna probado, con los avisos recibidos.
- [ ] Sabes desplegar y volver a una versión anterior con el script de T07c2 (con el backup previo).
- [ ] Si se hicieron pruebas de carga (T28) en el VPS: BD y volumen de imágenes **vaciados** antes de invitar (sin usuarias ni datos de prueba).

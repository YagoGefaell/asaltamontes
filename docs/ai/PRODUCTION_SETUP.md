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

# Usuario de trabajo (el runner y tú)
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

## 6. Variables de la app (`/etc/github-runner.env`)
Crea el fichero con **secretos nuevos**, distintos de los de la Pi. La lista completa de variables está en `.env.example` y en el README (T07c1/T07c2 la completan).
```bash
openssl rand -base64 48   # úsalo para JWT_SECRET, DATABASE_PASSWORD, MEDIA_SIGNING_SECRET (uno distinto para cada una)
sudo nano /etc/github-runner.env
sudo chown deploy:deploy /etc/github-runner.env && sudo chmod 600 /etc/github-runner.env
```
Valores propios del servidor público:
```
APP_DOMAIN=<dominio>
ACME_EMAIL=<tu correo, para avisos de Let's Encrypt>
APP_BASE_URL=https://<dominio>
COOKIE_SECURE=true
REGISTRATION_MODE=INVITE_ONLY
SPRING_PROFILES_ACTIVE=prod
# MAIL_* del paso 8 y GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET del paso 7
```

## 7. Google (inicio de sesión)
En Google Cloud Console, en el mismo proyecto del cliente OAuth que usas ahora:
1. **APIs y servicios → Credenciales →** tu cliente web → **Orígenes de JavaScript autorizados**: añade `https://<dominio>`. Si hay URIs de redirección, añade también las del dominio.
2. **Pantalla de consentimiento de OAuth**:
   - Pon el nombre y el logo de la app, el correo de soporte y las URLs de privacidad y términos (`https://<dominio>/legal/privacidad` y `/legal/terminos`).
   - Pulsa **Publicar la app**: en modo *Testing* solo entran las cuentas que añadas a mano.
   - Con los permisos básicos (correo, perfil) no hace falta la verificación de Google. Si añades logo, Google puede pedir una revisión de marca de unos días: hazlo con tiempo.

## 8. Correo (Resend)
1. Resend → **Domains → Add domain**: `app.asaltamontesfemale.com`. Enviar desde el subdominio deja intactos el SPF y el correo del dominio de la web.
2. Copia en tu DNS los registros que te da (SPF, DKIM y, si lo pide, MX de retorno) y espera a que salga **Verified**.
3. Recomendado: un registro `TXT` de DMARC en `_dmarc.app.asaltamontesfemale.com` con `v=DMARC1; p=none; rua=mailto:<tu correo>`.
4. **API Keys → Create** (solo permiso de envío) y en `/etc/github-runner.env`:
```
MAIL_HOST=smtp.resend.com
MAIL_PORT=587
MAIL_USER=resend
MAIL_PASSWORD=<API key>
MAIL_FROM=Asaltamontes Female <hola@app.asaltamontesfemale.com>
```

## 9. Runner de GitHub (solo cuando esté mergeada T07c2)
**Importante**: todo runner registrado lleva la etiqueta `self-hosted`. Mientras `deploy.yml` diga solo `runs-on: self-hosted`, el VPS podría coger un deploy antes de tiempo. Regístralo cuando T07c2 esté en `main`.
1. GitHub → repo → **Settings → Actions → Runners → New self-hosted runner → Linux / ARM64**. Sigue los comandos de descarga como `deploy`, en `~/actions-runner`.
2. Al configurar:
```bash
./config.sh --url https://github.com/YagoGefaell/asaltamontes --token <token> --name vps-hetzner --labels production
sudo ./svc.sh install deploy
sudo ./svc.sh start
```
3. En la Pi, cambia la etiqueta de su runner a `pi`, o dale de baja si ya no lo quieres (Settings → Actions → Runners).

## 10. Primera puesta en marcha
1. Actions → **Deploy Asaltamontes → Run workflow** (o un merge a `main`). Caddy obtiene el certificado en el primer arranque.
2. Abre `https://<dominio>` en el móvil y crea tu cuenta de admin como hiciste en la Pi.
3. Genera las invitaciones desde el panel de administración.
4. Comprueba la nota de `https://www.ssllabs.com/ssltest/` (objetivo: A o A+).

## 11. Copias externas (con la PR de T07c3)
La PR traerá el script y su checklist. Lo que te tocará a ti:
1. Contratar la Storage Box (BX11) y activar el acceso SSH.
2. Crear la contraseña de restic y guardarla también **fuera del servidor**, en tu gestor de contraseñas. Sin ella, las copias no se pueden recuperar.
3. Activar el timer y hacer una restauración de prueba.

## 12. Apagar la producción de la Pi
Cuando el VPS funcione, para el stack de producción de la Pi sin borrar sus volúmenes: `docker compose --env-file /etc/github-runner.env down`, sin `-v`, desde el checkout del runner. Desde entonces, la Pi es solo pruebas y agentes.

## 13. Papeles (fuera del repo)
- **Acuerdo de encargo del tratamiento con Hetzner** (DPA): se acepta online en la consola de Hetzner.
- **Acuerdo de encargo entre la asociación y tú** (D-028).
- La política de privacidad se actualiza en T07c4: Hetzner como encargado y el destino de las copias.

## Checklist de salida (antes de invitar a la primera corredora)
- [ ] `https://<dominio>` con nota A/A+ en SSL Labs; `http://` redirige a `https://`.
- [ ] Login con correo y con Google desde el móvil; la cookie de refresh sale con `Secure`.
- [ ] Llega el correo de verificación y no cae en spam.
- [ ] No se puede registrar nadie sin código de invitación.
- [ ] Backup diario generado, copia externa hecha y **restauración probada desde ella**.
- [ ] Monitor externo activo (T27d) y avisos al móvil o al correo.
- [ ] La Pi ya no despliega producción.
- [ ] Si se hicieron pruebas de carga (T28) en el VPS: BD y volumen de imágenes **vaciados** antes de invitar (sin usuarias ni datos de prueba).

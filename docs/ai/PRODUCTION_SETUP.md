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

## 10. Desplegar (la primera vez y cada vez que quieras subir cambios)
1. Prueba antes en la Pi (staging) lo que vas a subir. Después, en el VPS:
```bash
ssh asaltamontes-vps
cd ~/asaltamontes
scripts/deploy/deploy-public.sh --dry-run   # qué commits entran y qué haría
scripts/deploy/deploy-public.sh             # backup, pull, build, up, pruebas de humo
```
   La primera vez, Caddy obtiene el certificado al arrancar (unos segundos). El script llega con T07c2; hasta entonces no despliegues.
2. Abre `https://<dominio>` en el móvil y crea tu cuenta de admin como hiciste en la Pi.
3. Genera las invitaciones desde el panel de administración.
4. Comprueba la nota de `https://www.ssllabs.com/ssltest/` (objetivo: A o A+).

## 11. Copias externas (aparcadas, D-039)
> **Demo cerrada: no se hace** (D-039). Se retoma con T07c3 (#318) antes de la demo ampliada. Lo de abajo es para entonces.

La PR traerá el script y su checklist. Lo que te tocará a ti:
1. Contratar la Storage Box (BX11) y activar el acceso SSH.
2. Crear la contraseña de restic y guardarla también **fuera del servidor**, en tu gestor de contraseñas. Sin ella, las copias no se pueden recuperar.
3. Activar el timer y hacer una restauración de prueba.

## 12. Monitor externo (T27d, UptimeRobot)
1. Crea una cuenta gratuita en https://uptimerobot.com con el correo que vayas a mirar. Revisa que las condiciones del plan gratuito permiten el uso para una asociación; si no, Better Stack sirve igual, con los mismos datos. Opcional: la app móvil de UptimeRobot, para recibir los avisos como push.
2. *New monitor*: tipo **Keyword**, URL `https://app.asaltamontesfemale.com/actuator/health`, palabra clave `UP`, alerta cuando **no existe** (*Keyword not exists*), intervalo de **5 min**. Si tu plan lo ofrece, activa también el aviso de caducidad del certificado.
3. Prueba, antes de invitar a nadie:
   ```bash
   cd ~/asaltamontes
   C="docker compose --env-file /etc/asaltamontes.env -f docker-compose.yml -f docker-compose.public.yml"
   $C stop backend     # en 5-10 min llega el aviso (nginx responde 502)
   $C start backend    # y después el de recuperación
   ```
4. Si salta un aviso: `$C ps` (qué no está `healthy`), `$C logs --tail 200 backend` (o `frontend`, `caddy`, `db`), `df -h` y `free -m`. Para levantar lo que falte, `$C up -d --wait`. Si el servidor no responde, entra por la consola de Hetzner Cloud. Si un despliegue lo ha roto, vuelve a la versión anterior (sección 10 y README).

## 13. La Pi como staging
La Pi sigue desplegando cada merge a `main`, como hasta ahora. Es el sitio donde ves los cambios antes de subirlos al VPS. Sus datos son de prueba y no se mezclan con los del VPS.

## 14. Papeles (fuera del repo)
- **Acuerdo de encargo del tratamiento con Hetzner** (DPA): se acepta online en la consola de Hetzner.
- **Acuerdo de encargo entre la asociación y tú** (D-028).
- La política de privacidad se actualiza en T07c4: Hetzner como encargado y el destino de las copias.

## Checklist de salida (antes de invitar a la primera corredora)
- [ ] `https://<dominio>` con nota A/A+ en SSL Labs; `http://` redirige a `https://`.
- [ ] Login con correo y con Google desde el móvil; la cookie de refresh sale con `Secure`.
- [ ] Llega el correo de verificación y no cae en spam.
- [ ] No se puede registrar nadie sin código de invitación.
- [ ] Backup diario generado y **restauración probada** en una BD temporal (`restore.sh … restore_check`, README «Backups»). Sin copia externa en la demo cerrada (D-039).
- [ ] Monitor de UptimeRobot activo (sección 12), con el aviso de caída y el de recuperación probados.
- [ ] Sabes desplegar y volver a una versión anterior con el script de T07c2 (con el backup previo).

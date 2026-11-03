# Intentionally empty: nginx is the first hop (Pi, local dev), so $remote_addr is the real peer and
# proxy_headers.inc overwrites X-Forwarded-For with it. docker-compose.public.yml mounts
# realip-proxy.inc over this file when Caddy sits in front (BUG-041).

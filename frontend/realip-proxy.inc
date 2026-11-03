# Only mounted by docker-compose.public.yml (Caddy in front of nginx, BUG-041).
# Caddy overwrites X-Forwarded-For with the address it sees from the client (never appends to what the client
# sent), so the header it forwards is trustworthy as long as it comes from the compose network. nginx is not
# published on the host in that setup: only private addresses (Docker bridge networks) can reach it, so trusting the
# private ranges is safe. $remote_addr then becomes the real client IP, which proxy_headers.inc forwards to the
# backend (rate limit per IP) and which limit_req and the access log use.
set_real_ip_from 10.0.0.0/8;
set_real_ip_from 172.16.0.0/12;
set_real_ip_from 192.168.0.0/16;
real_ip_header X-Forwarded-For;
real_ip_recursive on;

FROM node:24-alpine AS build

WORKDIR /app

ARG VITE_GOOGLE_CLIENT_ID
# Empty by default: the app calls the backend on its own origin through nginx (T07)
ARG VITE_API_URL=""
# Service worker (T26b): see README
ARG VITE_PWA_DISABLED=""
ARG VITE_PWA_KILL_SWITCH=""

ENV VITE_GOOGLE_CLIENT_ID=${VITE_GOOGLE_CLIENT_ID}
ENV VITE_API_URL=${VITE_API_URL}
ENV VITE_PWA_DISABLED=${VITE_PWA_DISABLED}
ENV VITE_PWA_KILL_SWITCH=${VITE_PWA_KILL_SWITCH}

COPY package*.json .

RUN npm ci

COPY . .

RUN npm run build

FROM nginx:stable-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY proxy_headers.inc /etc/nginx/conf.d/proxy_headers.inc
COPY realip.inc /etc/nginx/conf.d/realip.inc

COPY --from=build /app/dist /usr/share/nginx/html

# Runtime configuration (T47a): the official nginx entrypoint runs this at every start and writes /config.js
# from GOOGLE_CLIENT_ID, PWA_DISABLED and PWA_KILL_SWITCH. The kill-switch worker and the original sw.js live in
# /opt/runtime. The build args above stay as the fallback while the compose file still passes them.
RUN mkdir -p /opt/runtime
COPY docker/sw-kill.js /opt/runtime/sw-kill.js
COPY --chmod=755 docker/40-runtime-config.sh /docker-entrypoint.d/40-runtime-config.sh

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]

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

# Source maps (T27c): only when images.yml says so (a release publish with the SENTRY_AUTH_TOKEN secret). As a build
# arg so that the layer cache never hands back a build made without them. Hidden: the bundles do not mention them.
ARG SENTRY_SOURCEMAPS=false
RUN SENTRY_SOURCEMAPS=${SENTRY_SOURCEMAPS} npm run build

# Upload the maps to Sentry and delete them, always: the final stage must not contain a single .map.
# The token is a BuildKit secret (mounted only during this RUN, never a build arg, never in a layer, absent on pull
# requests). Without it nothing is uploaded and the stacks stay minified. A failed upload does not block the release.
ARG SENTRY_RELEASE=""
ARG SENTRY_ORG=""
ARG SENTRY_PROJECT=""
RUN --mount=type=secret,id=sentry_auth_token,required=false \
    if [ "${SENTRY_SOURCEMAPS}" = "true" ] && [ -s /run/secrets/sentry_auth_token ]; then \
      if [ -z "${SENTRY_RELEASE}" ] || [ -z "${SENTRY_PROJECT}" ]; then echo "WARNING: SENTRY_RELEASE/SENTRY_PROJECT empty, source maps not uploaded"; else \
        # The CLI is installed first WITHOUT the token (its transitive install scripts never see it); then it gets it
        npx --yes @sentry/cli@3.8.2 --version >/dev/null \
        && npx --yes @sentry/cli@3.8.2 sourcemaps inject dist \
        && SENTRY_AUTH_TOKEN="$(cat /run/secrets/sentry_auth_token)" SENTRY_ORG="${SENTRY_ORG}" SENTRY_PROJECT="${SENTRY_PROJECT}" \
          npx --yes @sentry/cli@3.8.2 sourcemaps upload --release "${SENTRY_RELEASE}" dist \
        || echo "WARNING: the source maps were not uploaded to Sentry"; \
      fi; \
    fi; \
    find dist -name '*.map' -delete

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

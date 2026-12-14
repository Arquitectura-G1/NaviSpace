FROM node:24.24.0-bookworm-slim AS build
WORKDIR /workspace
COPY frontend/package.json frontend/package-lock.json frontend/.npmrc ./
RUN npm ci
COPY frontend/index.html frontend/tsconfig.json frontend/vite.config.ts ./
COPY frontend/src/ src/
RUN npm run build

FROM caddy:2.11.9-alpine
COPY deployment/caddy/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /workspace/dist/ /srv/navispace/

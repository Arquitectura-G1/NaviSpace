FROM node:24.24.0-bookworm-slim AS build
WORKDIR /workspace
COPY package.json package-lock.json .npmrc ./
RUN npm ci
COPY index.html tsconfig.json vite.config.ts ./
COPY src/ src/
COPY tests/ tests/
RUN npm run build

FROM caddy:2.11.9-alpine
COPY deployment/caddy/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /workspace/dist/ /srv/navispace/

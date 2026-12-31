# Stage 1: Build Web Admin SPA (admin-web/dist)
FROM node:22-alpine AS web-builder
WORKDIR /build/admin-web

COPY admin-web/package*.json ./
RUN npm ci

COPY admin-web/ ./
RUN npm run build

# Stage 2: Build Backend CMS API (backend/dist)
FROM node:22-alpine AS backend-builder
WORKDIR /build/backend

COPY backend/package*.json ./
RUN npm ci

COPY backend/ ./
RUN npm run build

# Stage 3: Minimal production runtime (same-origin Fastify API + Web Admin SPA)
FROM node:22-alpine AS runtime
WORKDIR /app

COPY backend/package*.json ./
RUN npm ci --omit=dev && npm cache clean --force

COPY --from=backend-builder /build/backend/dist ./dist
COPY backend/seed/raw ./seed/raw
COPY --from=web-builder /build/admin-web/dist ./public

RUN mkdir -p /app/data /app/storage/releases && chown -R node:node /app/data /app/storage/releases

USER node

ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=3001 \
    ADMIN_WEB_DIST_DIR=/app/public \
    SEED_RAW_DIR=/app/seed/raw \
    AUTO_SEED_ON_START=true

EXPOSE 3001

CMD ["node", "dist/server.js"]

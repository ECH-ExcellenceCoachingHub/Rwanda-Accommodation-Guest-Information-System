# RAGIS web (Next.js BFF) image. Multi-stage; runs the standalone server as a non-root user.
# No configuration is baked in: every setting (OIDC client secret, Redis URL, session key, ...) is
# injected at runtime from the secrets manager (see .env.example).
FROM node:22-alpine AS deps
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

FROM node:22-alpine AS build
WORKDIR /src
ENV NEXT_TELEMETRY_DISABLED=1
COPY --from=deps /src/node_modules ./node_modules
COPY . .
RUN npm run build

FROM node:22-alpine
RUN addgroup -S ragis && adduser -S -G ragis -H ragis
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
COPY --from=build --chown=ragis:ragis /src/.next/standalone ./
COPY --from=build --chown=ragis:ragis /src/.next/static ./.next/static
COPY --from=build --chown=ragis:ragis /src/public ./public
USER ragis
EXPOSE 3000
CMD ["node", "server.js"]

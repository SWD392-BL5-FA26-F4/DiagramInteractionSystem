# syntax=docker/dockerfile:1
# DICS collaboration sidecar (Node.js Yjs). Spring Boot stays the DB writer;
# this service only holds Y.Doc in RAM and calls back for authz/flush.
FROM node:20-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci || npm install
COPY tsconfig.json ./
COPY src ./src
RUN npm run build && npm prune --omit=dev

FROM node:20-alpine
WORKDIR /app
ENV NODE_ENV=production
COPY --from=build /app/node_modules ./node_modules
COPY --from=build /app/dist ./dist
COPY package*.json ./
EXPOSE 4600
USER node
CMD ["node", "dist/server.js"]

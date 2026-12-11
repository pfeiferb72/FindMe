# ---- Build ----
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# ---- Auslieferung über Nginx (Reverse Proxy für /api) ----
FROM nginx:stable-alpine
ENV BACKEND_UPSTREAM=backend:8080 \
    ADMIN_ALLOW=all \
    TRUSTED_PROXY=172.31.250.10
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 8080

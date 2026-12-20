# syntax=docker/dockerfile:1
# Portal web: se compila con Node y se sirve con nginx (que también reparte /api/... entre los microservicios)

# Etapa 1: compilar el portal
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Etapa 2: servir los archivos estáticos con nginx
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80

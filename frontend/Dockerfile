# syntax=docker/dockerfile:1
# Tầng build: Vite đóng gói dist.
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Tầng chạy: nginx phục vụ file tĩnh; cấu hình thật mount từ deploy/nginx/default.conf.
FROM nginx:stable-alpine
COPY --from=build /src/dist /usr/share/nginx/html

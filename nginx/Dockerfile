# nginx with the web panel inside. Build from the repository root: docker build -f nginx/Dockerfile .
FROM node:22-alpine AS build
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ .
RUN npm run build

FROM nginx:1.30-alpine
RUN rm /etc/nginx/conf.d/default.conf
COPY nginx/common.conf /etc/nginx/conf.d/00-common.conf
COPY nginx/snippets/ /etc/nginx/snippets/
COPY nginx/templates/ /etc/nginx/templates/
COPY --from=build /web/dist /usr/share/nginx/html

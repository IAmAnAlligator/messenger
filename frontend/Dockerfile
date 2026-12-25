# Base dependencies
FROM node:22-alpine AS base

WORKDIR /app

COPY package*.json ./

RUN npm ci


# Development
FROM base AS development

COPY . .

EXPOSE 5173

CMD ["npm", "run", "dev", "--", "--host", "0.0.0.0"]


# Production build
FROM base AS build

COPY . .

ARG VITE_WEB_PUSH_VAPID_PUBLIC_KEY

ENV VITE_WEB_PUSH_VAPID_PUBLIC_KEY=${VITE_WEB_PUSH_VAPID_PUBLIC_KEY}

RUN npm run build


# Production runtime
FROM nginx:alpine AS production

COPY nginx.conf /etc/nginx/conf.d/default.conf

COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80
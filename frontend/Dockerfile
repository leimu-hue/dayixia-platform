# 前端镜像：Node 构建静态产物，Nginx 提供静态资源并反向代理 /api。
FROM node:22-alpine AS build
WORKDIR /app

RUN npm install -g pnpm@12

# 依赖清单先入层，源码变更不触发重新安装
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile

COPY . .
RUN pnpm build

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80

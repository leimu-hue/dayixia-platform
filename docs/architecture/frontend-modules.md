# 前端模块与分层

## 目录分层

| 目录 | 职责 |
| --- | --- |
| `src/pages/` | 按业务领域组织的页面，只做页面编排 |
| `src/components/` | 按领域组织的组件；跨领域通用件放 `components/common/` |
| `src/api/` | 请求出口、契约类型与领域 API；禁止组件直接拼 URL 或调用 `fetch` |
| `src/context/` | 登录态、主题等全局上下文 |
| `src/router/` | 导航配置、路由派生、角色守卫与懒加载入口 |

新增业务模块时在 `pages/`、`components/` 下增加领域子目录，不新开顶层目录。引用统一走 `@/` 别名。

## 路由、菜单与外壳

- `src/router/navigation.tsx` 是菜单和路由的单一事实来源：路径、名称、图标、准入角色只维护一份，由导航菜单和路由表共同派生。
- 页面通过导航配置中的 `lazyPage` 注册并按路由分包，不在页面内绕过懒加载。
- 守卫按导航角色的集合推导：含游客为公开页，含普通用户需登录，仅管理员需管理员守卫。
- 除登录页和显式标记的全屏页面外，页面统一使用 `App.tsx` 中的唯一 ProLayout 外壳，不得自绘导航和主题。登录后在头部操作区渲染平台消息铃铛与右侧消息抽屉，不新增独立消息页面或菜单入口。视觉与组件约束见 `docs/constraints/frontend-styling.md`。

## 请求与状态边界

- 所有业务请求经 `src/api/` 的领域模块调用统一 `client.request`；组件不直接 `fetch`、不自行拼接接口地址。
- `client.ts` 统一处理同源凭据、CSRF 请求头、统一响应解析、超时、登录态失效提示、静默续期与请求重放。JSON 请求出口不承载流式响应，流式接口需单独的客户端通道。
- 错误类型与展示工具放 `api/errors.ts`；页面和组件从 `@/api/errors` 读取，不直接引用 `api/client`，请求出口仅由 `api/` 领域模块调用。
- 接口契约类型放 `src/api/types/`，与后端契约字段、可空性和枚举取值对齐；跨领域共用值放 `api/types/common.ts`。
- 服务端状态由 react-query 管理，页面不复制服务端状态；登录态和主题分别由上下文维护。具体编码约束见 `docs/constraints/frontend-conventions.md`。

## 相关约束

- TypeScript、React、状态与页面约定：`docs/constraints/frontend-conventions.md`
- 组件库、Tailwind、主题与原型落地：`docs/constraints/frontend-styling.md`
- 认证、续期与跨站校验：`docs/constraints/auth.md`、`docs/architecture/key-data-flows.md`
- 接口契约同步：`docs/constraints/contracts-and-docs.md`

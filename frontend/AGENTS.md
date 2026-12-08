# AGENTS.md（frontend）

目录、命令、依赖、tsconfig / eslint / vite 配置都能从代码读出，此处只写**推导不出来的规则与坑**。

## 1. 编写规则

- 新增业务模块：在 `pages/`、`components/` 下加领域子目录，不新建顶层目录；跨领域通用件放 `components/common/`。
- 引用只用 `@/` 别名（含样式文件），不写 `../`、`./`。
- 样式用 CSS Modules：`X.module.css` 与组件同目录同名；不引入 Tailwind、Umi、Ant Design Pro 整套脚手架。
- 外壳统一 `ProLayout` + `ProForm` / `ProTable`，菜单按角色生成；不为单个页面自绘外壳，避免两套导航与主题色。
- 写 antd / ProComponents 前先 `pnpm exec antd info <Component>` 核对 API，不凭记忆猜。
- 服务端状态一律走 react-query，queryKey 按 `[领域, 资源, ...]`；不手写 `useEffect` + `setState` 拉数据或派生状态——React 19 下 `react-hooks/set-state-in-effect` 直接报错，能派生就算、能靠 `key` 重置就不写 effect。
- 请求只经 `api/`（`client.ts` 统一鉴权、CSRF、静默续期、超时）；组件不直接 `fetch`；展示错误用 `apiErrorMessage(error)`。
- 不写 `useMemo` / `useCallback` / `React.memo`：React Compiler 已启用；仅向命令式第三方库传稳定引用时手动 memo 并注释原因。
- 不关 tsconfig 严格项；不用 `any`，用 `unknown` 收窄。
- 与后端契约对应的枚举型字段（数字或字符串）不写联合字面量，也不写 `enum`：用 `const` 对象 + 派生联合类型（`export const X = { A: 0, B: 'B' } as const; export type X = (typeof X)[keyof typeof X]`），文案用 `Record<X, string>`（漏 key 编译报错）、选项从同一对象派生，不另手写值。业务代码禁止裸 `0` / `1` / `0 | 1` / `'UPLOAD'` / `=== 1` 这类字面量比较；跨领域共用值放 `api/types/common.ts`（对齐后端 `common.enums`），勿各领域重复定义。例外：UI 本地派生值（如筛选哨兵 `'all'`）与库/平台字面量（CSS 属性、HTTP method）保留联合类型。
- 测试放 `test/`，镜像 `src/` 结构，命名 `*.test.ts(x)`；`src/` 内不放测试文件。
- 依赖只用 pnpm 变更，提交 `pnpm-lock.yaml`，不提交 `package-lock.json`、`yarn.lock`。
- 交付前 `pnpm lint`、`pnpm typecheck`、`pnpm test`、`pnpm build` 全过。

## 2. 代码里看不出的坑

- 两版 TypeScript 并存：`tsc` 走 `@typescript/native`（7.x），`typescript` 包名留给 typescript-eslint 用的 6.x（`tsc6`）。别改回单一版本，直到 typescript-eslint 支持 TS 7。
- `pnpm test:e2e` 需后端先起在 `18080`，前端 dev server 由 Playwright 起在 `5199` 并代理过去；浏览器复用本机 Chrome，不下载 Playwright 自带浏览器。
- 环境变量清单见 `.env.example`，本地覆盖用 `.env.local`，shell `export` 同名变量优先。

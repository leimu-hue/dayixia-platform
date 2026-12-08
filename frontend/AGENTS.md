# AGENTS.md（frontend）

## 1. 目录职责

| 路径 | 职责 |
| --- | --- |
| `frontend/src/api` | 请求层与出入参类型 |
| `frontend/src/context` | 全局状态（如登录态） |
| `frontend/src/router` | 路由与守卫 |
| `frontend/src/pages` | 页面，层内按业务领域分子目录 |
| `frontend/src/components` | 组件，层内按业务领域分子目录 |
| `frontend/test` | 测试，目录结构与 `src/` 镜像（如 `test/components/ai/`）；`test/setup.ts` 为公共初始化 |

## 2. 命令

```bash
cd frontend
pnpm install
pnpm dev                             # http://localhost:5173，/api 代理到 8080（VITE_API_TARGET 可覆盖）
pnpm lint                            # ESLint 检查（含 React Compiler 诊断）
pnpm typecheck                       # 独立类型检查（tsc --noEmit，不产出文件）
pnpm test                            # Vitest 单次运行（pnpm test:watch 进入监听模式）
pnpm build
pnpm exec antd info <Component>      # 写 antd / ProComponents 代码前必须先查 API
```

环境变量：可用变量清单与默认值见 `.env.example`（入库），本地覆盖复制为 `.env.local`（不入库）；`vite.config.ts` 用 `loadEnv` 读取，shell `export` 的同名变量优先。

## 3. 硬性规则

- 目录分层固定为 `api/`（请求层与出入参类型）、`context/`（全局状态如登录态）、`router/`（路由与守卫）、`pages/` 与 `components/`；`pages/`、`components/` 层内按业务领域分子目录（如 `pages/user/`），新增业务模块在层内新增领域子目录，不新建顶层目录。
- 模块引用统一用 `@/` 别名（`@/*` → `src/*`，由 tsconfig `paths` 与 vite `resolve.alias` 提供），不写 `../`、`./` 相对路径。
- tsconfig 已开启全严格检查（`strict`、`noUncheckedIndexedAccess`、`exactOptionalPropertyTypes` 等），不得为绕过编译错误而关闭。
- 禁止显式 `any`（`@typescript-eslint/no-explicit-any = error`）；不确定类型用 `unknown` 并收窄。
- 类型检查与 lint 用两版 TypeScript：`tsc` 走 `@typescript/native`（7.x），`typescript` 包名留给 typescript-eslint 使用的 6.x 兼容包（`tsc6`）。改动 `package.json` 时不要把这两个别名改回去，直到 typescript-eslint 官方支持 TS 7。
- lint 规则集只启用语法级规则（typescript-eslint recommended、react-hooks、react-compiler）；暂不启用需要类型信息的 typed 规则。
- 默认不写 `useMemo` / `useCallback` / `React.memo`：项目已启用 React Compiler（`vite.config.ts` 中 `react({ compiler: true })`）。仅在需要把稳定引用传给命令式第三方库或 Compiler 不支持的模式时手动 memo，并注释原因。
- 包管理器固定 pnpm：只用 `pnpm add` / `pnpm remove` 变更依赖，提交 `pnpm-lock.yaml`，不提交 `package-lock.json`、`yarn.lock`。
- 写 antd / ProComponents 代码前先用 `pnpm exec antd info <Component>` 核对属性与用法，不凭记忆猜 API。
- 保持 Vite 轻量工程，不要引入 Umi、Ant Design Pro 官方整套脚手架或 Tailwind，除非用户明确要求。
- 测试用 Vitest（配置在 `vite.config.ts` 的 `test` 段，`test/setup.ts` 为公共初始化）：测试统一放 `frontend/test/`，目录结构与 `src/` 镜像（`src/components/ai/x.ts` → `test/components/ai/x.test.ts`），命名为 `*.test.ts` / `*.test.tsx`；不复用 `@/` 别名以外的相对路径，`src/` 内不出现测试文件。
- 布局优先 `ProLayout`，表单/表格优先 `ProForm` / `ProTable`。全站共用这一套外壳，菜单按角色生成；不再为单个页面另写自绘外壳，避免两套导航与两套主题色。
- 前端改动至少通过 `pnpm lint`、`pnpm typecheck` 与 `pnpm build`。

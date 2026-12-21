# AGENTS.md（frontend）

前端范围入口。先读本文件的前端边界、测试与工具链约定，再按任务进入对应专项文档。

## 1. 主题路由

| 任务 | 文档 |
| --- | --- |
| 目录分层、路由/菜单、请求与状态边界 | `docs/architecture/frontend-modules.md` |
| 认证续期、跨站校验、工作区交互流 | `docs/architecture/key-data-flows.md` |
| TypeScript、契约类型、React、状态、页面安全 | `docs/constraints/frontend-conventions.md` |
| 组件库、ProLayout、Tailwind、主题、原型落地 | `docs/constraints/frontend-styling.md` |
| 接口契约与文档规则 | `docs/constraints/contracts-and-docs.md` |

前后端共用规则见根 `AGENTS.md`。

## 2. 工具链陷阱

- 写 antd / ProComponents 前必须运行 `pnpm exec antd info <Component>` 核对当前版本 API，不凭记忆猜属性。
- 两版 TypeScript 并存：`tsc` 走 `@typescript/native`（7.x）；`typescript` 包名留给 typescript-eslint 使用的 6.x，兼容检查命令是 `tsc6`。
- 依赖只用 pnpm 变更并提交 `pnpm-lock.yaml`。安装依赖时使用镜像源：`pnpm install --registry=https://registry.npmmirror.com`。
- `pnpm-workspace.yaml` 中 `@ant-design/cssinjs` 版本覆盖用于避免 antd 与 Ant Design X 出现双实例并互相移除样式标签，不得移除该覆盖。
- `vite.config.ts` 中 `highlight.js/lib/languages/sql_more.js` 到 `sql.js` 的别名用于规避上游路径在 Linux/rolldown 下解析失败，不得移除。
- 本机开发服务默认端口 `5173`，`/api` 默认代理到 `http://localhost:8080`，可用 `VITE_API_TARGET` 覆盖。最低支持版本与命令基线见根 `README.md`。

## 3. 测试与夹具

- ESLint 门禁已包含：禁止显式 `any`、禁止 `dangerouslySetInnerHTML`/`innerHTML`、禁止相对路径导入（统一 `@/`）；页面/组件/上下文/路由目录禁止直接调用 `fetch`、禁止引用 `@/api/client`（错误类型与工具从 `@/api/errors` 引入）。
- 测试放 `test/`，镜像 `src/` 结构，命名 `*.test.ts(x)`；`src/` 内不放测试文件。
- Vitest 统一运行在 jsdom 下，配置入口为 `vite.config.ts` 的 `test` 段；测试前自动加载 `test/setup.ts`。
- 公共初始化只放 `test/setup.ts`：`@testing-library/jest-dom`、每例 `cleanup` 和 antd/lottie 依赖的浏览器 API 桩（如 `ResizeObserver`、`matchMedia`、canvas）。单个测试不重复 mock 这些全局能力。
- 用例之间不得依赖共享状态；设置 mock 或 spy 后在用例内恢复，不依赖测试顺序。

### E2E

- `pnpm test:e2e` 使用 Playwright，覆盖管理台与真实后端联调；用例集中在 `e2e/`。
- E2E 复用本机 Chrome，不下载 Playwright 自带浏览器；调用方需先启动真实后端，代理目标固定为 `http://localhost:8080`；前端 dev server 由配置在 `5199` 端口启动。
- E2E 不在 CI 执行，属于本地/手工联调验证。

## 4. 交付前验收与 CI

交付前 `pnpm lint`、`pnpm typecheck`、`pnpm test`、`pnpm build` 全过；不得用假数据或跳过用例掩盖失败。

- CI 按 `frontend/**` 变更触发前端任务，使用 pnpm 12 与 Node 22，执行 `pnpm install --frozen-lockfile`、`lint`、`typecheck`、`test`、`build`；不执行 E2E。
- 仅改文档或仓库根配置时不会触发前端任务，相关校验需本地完成。
- CI 门禁不提供“跳过检查”开关，失败必须修复后再合并。

# AGENTS.md（frontend）

## 1. 编写规则

- 新增业务模块时，在 `pages/`、`components/` 下加领域子目录，不开新的顶层目录。跨领域的通用件放 `components/common/`。
- 引用一律走 `@/` 别名。
- 业务样式优先 Tailwind，复杂局部样式可用 X.module.css。
- 外壳统一用 `ProLayout` 加 `ProForm` / `ProTable`，菜单按角色生成。不为单个页面自绘外壳，否则会出现两套导航和主题色。
- 写 antd / ProComponents 必须先跑 `pnpm exec antd info <Component>` 核对 API。
- 服务端状态一律走 react-query，queryKey 按 `[领域, 资源, ...]` 组织。不手写 `useEffect` 加 `setState` 拉数据或算派生状态。React 19 下 `react-hooks/set-state-in-effect` 会直接报错，能派生就算出来，能靠 `key` 重置就不写 effect。
- 请求只经 `api/`，`client.ts` 统一处理鉴权、CSRF、静默续期、超时。组件不直接 `fetch`。展示错误用 `apiErrorMessage(error)`。
- 不写 `useMemo` / `useCallback` / `React.memo`，React Compiler 已经启用。只有给命令式第三方库传稳定引用时才手动 memo，并在注释里写明原因。
- 与后端契约对应的枚举型字段（数字或字符串）使用 `const` 对象加派生联合类型：`export const X = { A: 0, B: 'B' } as const; export type X = (typeof X)[keyof typeof X]`。文案用 `Record<X, string>`，漏 key 就编译报错。选项从同一个对象派生，禁止手写值。业务代码里不写裸 `0` / `1` / `0 | 1` / `'UPLOAD'` / `=== 1` 这类字面量比较。跨领域共用的值放 `api/types/common.ts`，对齐后端的 `common.enums`，别在各领域重复定义。例外是 UI 本地派生值（比如筛选哨兵 `'all'`）和库或平台字面量（CSS 属性、HTTP method），这些保留联合类型。
- 测试放 `test/`，镜像 `src/` 结构，命名 `*.test.ts(x)`。`src/` 内不放测试文件。
- 依赖只用 pnpm 变更，提交 `pnpm-lock.yaml`。不提交 `package-lock.json`、`yarn.lock`。
- 交付前 `pnpm lint`、`pnpm typecheck`、`pnpm test`、`pnpm build` 全过。

## 2. 注意点

- 两版 TypeScript 并存。`tsc` 走 `@typescript/native`（7.x）；`typescript` 包名留给 typescript-eslint 用的 6.x，命令是 `tsc6`。

## TypeScript 类型安全
- 禁止使用 `any` 表达业务类型或函数参数/返回值。
- 外部输入（JSON、API 响应、`catch` 错误等）使用 `unknown`，访问属性前必须用类型守卫/校验收窄。
- 优先使用 `typeof`、`instanceof`、`in`、`Array.isArray` 或自定义 `x is T` 类型守卫。
- 例外：与无类型第三方库互操作时，可在最小范围使用局部断言并注明原因，禁止扩散到公共 API。

## Tailwind CSS 规范

### 基本约束
- 优先使用 Tailwind 工具类表达样式，禁止新增散落的 `.css` 类名；确需自定义样式时用 `@layer components` 或组件内封装。
- 禁止用内联 `style`，例外：运行时动态计算的值（如虚拟列表偏移、进度条百分比）可内联，但不得用于常规布局/颜色/间距。
- 颜色、间距、圆角、字号等一律使用主题 token（`bg-primary`、`p-4`、`rounded-md`），禁止硬编码十六进制色值和魔法像素值。
- 响应式采用移动优先：先写基础样式，再用 `sm:` / `md:` / `lg:` 覆盖，不要先写桌面再降级。

### 动态类名（关键）
- 禁止运行时拼接类名（如 `` `bg-${color}-500` ``），JIT 扫描不到会导致样式丢失。
- 条件类名必须完整枚举，并用 `cn()`（`clsx` + `tailwind-merge`）合并，确保冲突类后者覆盖前者：
  - ✅ `cn("px-2 py-1", isActive && "bg-primary text-white")`
  - ❌ `` `px-2 ${isActive ? "bg-primary" : ""}` ``
- 类名映射用静态对象/字典，例如 `const sizeMap = { sm: "text-sm", lg: "text-lg" } as const`。

### 任意值与逃逸
- 任意值（`w-[137px]`、`text-[#123456]`）仅在设计稿无法用现有 token 表达时使用，且需就近注释原因。
- 样式冲突一律通过类顺序 + cn()/tailwind-merge 解决，禁止 !important

### 组件抽象
- 同一组工具类在 3 处以上重复时，抽成组件或 `cva` 变体，不要继续复制。
- 谨慎使用 `@apply`：仅在第三方 DOM 无法改结构、或全局基础样式（如富文本渲染区）时使用。
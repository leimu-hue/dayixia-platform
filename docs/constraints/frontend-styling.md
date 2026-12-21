# 前端组件、样式与原型落地

## 组件体系与外壳

- 外壳统一使用 `ProLayout`，表单与表格优先使用 `ProForm` / `ProTable`；菜单按角色生成，不为单个页面自绘外壳，避免两套导航和主题色。
- 全站唯一外壳和全屏页例外见 `docs/architecture/frontend-modules.md`。
- 写 antd / ProComponents 代码前先执行 `pnpm exec antd info <Component>` 核对当前版本 API，不凭记忆猜属性。
- 优先复用公共组件与主题 token，不重复造交互控件。

## Tailwind 与主题

- 业务样式优先使用 Tailwind，复杂局部样式可用 `X.module.css`；禁止新增散落的全局 `.css` 类名，确需自定义时用 `@layer components` 或组件内封装。
- 禁止使用内联 `style`；仅运行时动态计算的值（如虚拟列表偏移、进度条百分比）可内联，且不得用于常规布局、颜色、间距。
- 颜色、间距、圆角、字号等一律使用主题 token（如 `bg-primary`、`p-4`、`rounded-md`），禁止硬编码十六进制色值和魔法像素值。
- 响应式采用移动优先：先写基础样式，再用 `sm:` / `md:` / `lg:` 覆盖，不先写桌面再降级。
- 禁止运行时拼接类名（如 `` `bg-${color}-500` ``），JIT 扫描不到会导致样式丢失；条件类名必须完整枚举，并用 `cn()`（`clsx` + `tailwind-merge`）合并。
- 类名映射使用静态对象或字典，例如 `const sizeMap = { sm: 'text-sm', lg: 'text-lg' } as const`。
- 任意值（如 `w-[137px]`、`text-[#123456]`）仅在设计稿无法用现有 token 表达时使用，并就近注释原因。
- 样式冲突通过类顺序加 `cn()` / `tailwind-merge` 解决，禁止 `!important`。
- 同一组工具类在 3 处以上重复时抽成组件或 `cva` 变体；谨慎使用 `@apply`，仅用于无法修改结构的第三方 DOM 或全局基础样式区域。

## 原型与视觉实现

- 前端原型页面固定放在 `docs/demo/`，只用于确认页面布局和元素位置。
- 正式实现按 antd / ProComponents 设计语言和主题 token 实现，不逐像素复刻原型的 CSS。
- 暗色主题下不得依赖写死颜色；主题切换和布局通过统一上下文与 token 生效。

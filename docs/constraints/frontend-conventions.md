# 前端编码与页面约定

## TypeScript 与契约类型

- 禁止用 `any` 表达业务类型或函数参数、返回值；外部输入（JSON、API 响应、存储内容、`catch` 错误等）使用 `unknown`，访问属性前用类型守卫或校验收窄。
- 优先使用 `typeof`、`instanceof`、`in`、`Array.isArray` 或自定义 `x is T` 类型守卫；与无类型第三方库互操作时仅允许最小范围局部断言并注释原因，不得扩散到公共 API。
- `src/api/types/` 与后端契约字段一一对齐，字段名、可空性、取值范围和后端一致，不自行增删字段或改大小写。
- 与后端契约对应的枚举型字段（数字或字符串）使用 `const` 对象加派生联合类型：`export const X = { A: 0, B: 'B' } as const; export type X = (typeof X)[keyof typeof X]`；文案用 `Record<X, string>` 保证漏 key 编译报错；选项从同一对象派生，不写 `enum` 或联合字面量。
- 业务代码不写裸 `0` / `1` / `0 | 1` / `'UPLOAD'` / `=== 1` 这类字面量比较；UI 本地派生值（如筛选哨兵 `'all'`）和库或平台字面量可保留联合类型。
- 跨领域共用值放 `api/types/common.ts`，与后端 `common.enums` 对齐，不在各领域重复定义。

## React、状态与数据

- 服务端状态一律走 react-query，queryKey 按 `[领域, 资源, ...]` 组织，mutation 成功后使对应前缀失效。
- 不手写 `useEffect` 加 `setState` 拉数据或计算派生状态；能直接派生就计算，能靠 `key` 重置就不写 effect；React 19 的 `react-hooks/set-state-in-effect` 会直接报错。
- 不写 `useMemo` / `useCallback` / `React.memo`，React Compiler 已启用；仅给命令式第三方库传稳定引用时允许手动 memo 并在注释说明原因。
- Hooks 不在条件或循环中调用；effect 内订阅、定时器、事件监听必须返回清理函数。
- 页面只做编排，请求、表单、表格与业务规则分离，单组件不混合数据请求与复杂计算。
- 请求只能经 `api/`，组件不直接 `fetch`；错误展示统一用 `apiErrorMessage(error)`，不把堆栈、状态码细节或后端内部信息直接渲染，不用假数据掩盖失败。请求出口与续期行为见 `docs/architecture/frontend-modules.md`。
- 模块保持无副作用，不在顶层发请求、读写 storage 或修改全局状态；纯逻辑优先并便于测试覆盖。

## 页面安全与可访问性

- 禁止 `dangerouslySetInnerHTML` 与 `innerHTML`，Markdown/富文本只走受控 Markdown 组件，不手拼 HTML 字符串。
- 列表 `key` 使用业务唯一值；动态增删或排序的列表不用索引作 key。
- 交互元素使用 antd 组件或语义标签，不用可点 `div`；图标按钮补 `aria-label`。
- 错误边界、加载态与无权限提示复用公共组件，不在页面内另造一套。
- 视觉、组件库与样式规则见 `docs/constraints/frontend-styling.md`。

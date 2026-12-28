# 后端模块与分层

## 模块边界

| 模块 | 职责 |
| --- | --- |
| `dayixia-common` | 统一响应、错误码、全局异常处理、国际化消息、跨模块公共契约 |
| `dayixia-cache` | 缓存自动装配、Caffeine 规格配置与缓存名常量 |
| `dayixia-file-resource` | 统一文件资源契约、存储、登记与异步清理 |
| `dayixia-ai` | 模型渠道与配置、技能与版本、智能体、项目会话与工作区、AI 运行时 |
| `dayixia-user` | 账号、认证鉴权、个人资料、头像、账号审核状态机与管理端用户管理 |
| `dayixia-message` | 平台消息存储、写入、当前用户消息读取与已读状态 |
| `dayixia-server` | 唯一可执行入口：启动类、全局配置、跨模块装配、跨领域对话与事件编排及部署资源 |

## 依赖方向

```text
server ──> ai / user / message / file-resource / common
ai     ──> common + file-resource 的 api 契约 + cache
user   ──> common + file-resource 的 api 契约 + cache
message ──> common
file-resource ──> common
cache          ──> common
```

- 业务模块可按需引入 `cache`；`cache` 禁止依赖 `ai`、`user`、`message`、`file-resource`、`server`。
- `message` 只依赖 `common`，不感知 `user` 的事件与实体；用户审核事件监听与跨模块编排集中在 `server`。
- 跨模块只引用对方 `api` 下的契约，不得引用 `impl`、`service` 等内部包；`common` 可直接使用。
- `file-resource` 只通过其 `api` 对外提供资源能力，调用方不得直接查询资源表。
- 使用约束见 `docs/constraints/backend-conventions.md`、`docs/constraints/database.md`、`docs/constraints/file-and-sandbox.md`。

## 包与分层

- 契约进 `api`；实现 `api` 接口的类进 `impl`，框架契约可再分层到 `impl/{security,storage}/{关注点}`；没有接口的具体类进 `service`。
- 不新增 `impl/support`、`impl/tool` 这类兜底包，支撑件只保留一层。
- 单领域模块按层分包；多领域模块先按领域分包，再在领域内分层，同一模块不得混用。
- `ai` 是多领域模块，领域包括 `agent`、`channel`、`modelconfig`、`runtime`、`skill`、`tool`、`workspace` 等；`user` 为单领域模块。
- 跨模块枚举放 `common.enums`，模块专属枚举放模块 `api/enums`；跨模块常量放 `common`。
- 测试包与被测主包同构；整上下文测试依赖包层级定位启动类。
- 模块依赖、`file-resource` 契约边界、Controller 不依赖 Mapper/实体、实体不碰 I/O 与业务协作者，由 `dayixia-server` 的 `ArchitectureTest` 自动校验。

## 装配与全局基础设施

- 多模块装配、全局配置和全局基础设施集中放 `server`，包括分页拦截器、`LikeEscapeInterceptor`、全局 `AuditMetaObjectHandler` 和跨领域编排。
- 模块级 `persistence` 只作为本模块 Mapper 扫描落点，不放业务代码，也不定义 `MetaObjectHandler`。
- 配置值只放 `server` 的 `application.yml`，模块不带 yml 片段；`@ConfigurationProperties` 类跟所属模块走。配置约束见 `docs/constraints/deployment.md`。

## 相关约束

- 编码、接口与错误码：`docs/constraints/backend-conventions.md`
- 数据库、迁移与 MyBatis：`docs/constraints/database.md`
- 认证、权限与跨源：`docs/constraints/auth.md`
- 配置、画像与部署：`docs/constraints/deployment.md`
- 工作区、工具、导入与文件存储：`docs/constraints/file-and-sandbox.md`
- 跨模块请求与数据流：`docs/architecture/key-data-flows.md`

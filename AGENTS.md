# AGENTS.md

本文件面向在本仓库中工作的 AI Agent（含代码助手），是提交代码前必须遵守的约定。与用户当次明确要求冲突时，以用户要求为准。

## 1. 项目概览

「搭一下」：以 AI 开发实战 + 后端架构设计为核心的企业级 AI 代码生成平台教程项目，monorepo 结构，分为 `backend/`（Spring Boot 多模块）与 `frontend/`（Vite + React）两部分。

依赖版本与技术栈以 `backend/pom.xml`、`frontend/package.json` 及各配置文件为准。

## 2. 目录职责

| 路径 | 职责 |
| --- | --- |
| `backend/dayixia-common` | 公共能力：统一响应、错误码、全局异常、国际化消息 |
| `backend/dayixia-cache` | 缓存模块：缓存基础设施自动装配、规格配置、缓存名常量，业务模块引入即用 |
| `backend/dayixia-ai` | AI 能力：Spring AI 模型接入、智能体与工作流封装 |
| `backend/dayixia-user` | 用户模块：账号、认证鉴权、个人资料、头像上传与管理端用户管理 |
| `backend/dayixia-server` | 服务入口：启动类、全局配置、跨模块装配（唯一可执行 jar） |
| `frontend/src` | 页面与业务代码：`api/` 请求层与出入参类型、`context/` 登录态、`pages/` 与 `components/`（层内按业务领域分子目录）、`router/` 路由与守卫 |
| `docs/hld` | 需求与概要设计文档 |
| `docs/demo` | 前端 demo 界面（原型、示例页面）：只界定页面结构与元素位置，不作为样式验收标准 |
| `sql/` | 数据库初始化脚本 |

依赖方向：`dayixia-server → dayixia-ai / dayixia-user → dayixia-common`；缓存基础设施 `dayixia-cache` 由业务模块按需引入（当前 `dayixia-user → dayixia-cache`），禁止反向依赖。

### 2.1 模块边界口径

- 业务接口（Controller）与出入参契约跟领域走，放在所属模块内；`dayixia-server` 不放业务接口，也不直接依赖任何模块的 `impl` 包，跨模块只依赖 `api` 契约。
- 配置值放 `dayixia-server` 的 `application.yml`；`@ConfigurationProperties` 类跟模块走，模块不自带 yml 片段。
- 需要同时依赖多个模块才能成立的装配，以及全局基础设施（如 MyBatis-Plus 分页拦截器），放 `dayixia-server`；模块内只保留本模块的 Mapper 扫描与领域配置。
- 测试分层：模块内只写不启动 Spring 容器的测试（单元测试、`MockMvcBuilders.standaloneSetup` 切片测试）；`@SpringBootTest` 等整上下文测试只放 `dayixia-server`。`spring-boot-starter-test` 各模块以 `test` scope 自持——不进产物、不传递给下游。

## 3. 命令

### 后端

```bash
cd backend
mvn -DskipTests install              # 首次或改动 common/ai 后：安装各模块到本地仓库
mvn -pl dayixia-server spring-boot:run
mvn -B -DskipTests package           # 提交前构建
mvn -B test                          # 有行为变更时
```

### 前端

```bash
cd frontend
npm install
npm run dev                          # http://localhost:5173，/api 代理到 8080
npm run lint                         # biome lint + tsc
npm run build
npx antd info <Component>            # 写 antd / ProComponents 代码前必须先查 API
```

## 4. 硬性规则

### 4.1 后端（Java）

- 遵循守卫式写法：先拒绝非法输入，正常流程保持平直；不写空 `catch`、`printStackTrace`，不吞异常。
- 错误码集中声明在 `ErrorCode` 枚举；面向用户的消息走 i18n（`messages*.properties`），禁止在代码中硬编码中文提示。
- 日志一律英文、参数化，异常对象放最后一个参数；不记录密码、Token、API Key 等敏感信息。
- Controller 只做 HTTP 入参/出参，不写业务规则；事务边界在 Service；外部输入在边界处校验。
- 实体（`entity` 包）只承载表数据与「本行数据自身的派生判断」：无副作用、无 I/O、不抛业务异常的方法可以进实体（如 `AiChannel#isApiKeyConfigured`、`AiModel#isDefaultModel`、`AiModel#isEnabled`、`SysUser#isNormal`）；依赖注入协作者、错误码、日志，或需要其他实体状态 / 配置策略的逻辑必须留在 Service。
- 跨模块共用的全局常量放 `dayixia-common` 的 `Constants`（如分页口径），不各模块重复定义；只在单个模块内使用的常量留在使用处，不向 common 堆积。
- 配置通过 `application.yml` + 环境变量或 `@ConfigurationProperties` 管理，禁止硬编码账号、密钥、URL。
- 新增表：小写下划线命名，必含审计字段（`create_user_id`、`update_user_id`、`create_time`、`update_time`、`is_deleted`），业务删除走逻辑删除，SQL 必须参数化（MyBatis `#{}`）。
- 行为变更必须同步补测试（JUnit 5 + Mockito + AssertJ），交付前实际运行并确认执行用例数 > 0，不能用「0 tests」冒充通过。
- 不要删除或改动父 POM 中的注解处理配置（`<proc>full</proc>`、`lombok` / `mapstruct-processor` / `lombok-mapstruct-binding` 三条 processor path）：JDK 23+ 默认关闭注解处理，删了 Lombok 与 MapStruct 都会失效。

### 4.2 前端（TypeScript / React）

- 目录分层固定为 `api/`（请求层与出入参类型）、`context/`（全局状态如登录态）、`router/`（路由与守卫）、`pages/` 与 `components/`；`pages/`、`components/` 层内按业务领域分子目录（如 `pages/user/`），新增业务模块在层内新增领域子目录，不新建顶层目录。
- 模块引用统一用 `@/` 别名（`@/*` → `src/*`，由 tsconfig `paths` 与 vite `resolve.alias` 提供），不写 `../`、`./` 相对路径。

- tsconfig 已开启全严格检查（`strict`、`noUncheckedIndexedAccess`、`exactOptionalPropertyTypes` 等），不得为绕过编译错误而关闭。
- 禁止显式 `any`（Biome `suspicious.noExplicitAny = error`）；不确定类型用 `unknown` 并收窄。
- 默认不写 `useMemo` / `useCallback` / `React.memo`：项目已启用 React Compiler（`vite.config.ts` 中 `react({ compiler: true })`）。仅在需要把稳定引用传给命令式第三方库或 Compiler 不支持的模式时手动 memo，并注释原因。
- 写 antd / ProComponents 代码前先用 `npx antd info <Component>` 核对属性与用法，不凭记忆猜 API。
- 保持 Vite 轻量工程，不要引入 Umi、Ant Design Pro 官方整套脚手架或 Tailwind，除非用户明确要求。
- 布局优先 `ProLayout`，表单/表格优先 `ProForm` / `ProTable`。全站共用这一套外壳，菜单按角色生成；不再为单个页面另写自绘外壳，避免两套导航与两套主题色。
- 前端改动至少通过 `npm run lint` 与 `npm run build`。

### 4.3 通用

- 最小可行改动：不重构未要求重构的代码，不改无关格式，不删除无关代码；每一行改动都应能追溯到需求。
- 不新增未被要求的依赖、抽象层或工具类；标准库或已有依赖能解决就不加新东西。
- 提交信息使用 Conventional Commits（`feat` / `fix` / `chore` / `docs` / `refactor` / `test` + 作用域），一个提交只做一件事。
- 需求与概要设计文档统一写入 `docs/hld/`；前端 demo 界面（原型、示例页面）统一写入 `docs/demo/`，不要散落到其他目录。
- `docs/demo` 原型只用于确认页面布局方式与元素位置；视觉实现以 antd / ProComponents 的设计语言和主题 token 为准，不逐像素复刻原型 CSS。
- 改动文档时保持与实现一致；README 是项目的正式介绍，沿用其口吻与准确性要求。

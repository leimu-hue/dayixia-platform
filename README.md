# 搭一下 · 企业级 AI 代码生成平台

基于 Spring Boot 4、Spring AI 与 React 构建的企业级 AI 应用生成平台。用户以自然语言描述需求，平台自动完成需求解析、生成策略选择与代码生成，并以流式输出实时呈现执行过程，最终产出可直接预览、编辑与部署的完整应用。

## 项目简介

「搭一下」是一套以 AI 开发实战与后端架构设计为核心的企业级 AI 代码生成平台，对标大厂 AI 应用生成类产品的完整技术链路。平台覆盖 AI 应用从需求输入、智能生成、可视化修改到部署发布的全生命周期，并配套面向运营与管理侧的企业级后台能力，重点实践 AI 智能体开发、工具调用与 AI 工作流等前沿技术方向。

## 核心能力

### 1. 智能代码生成

用户输入需求描述后，AI 自动分析需求并选择合适的生成策略，通过工具调用直接生成代码文件（如项目结构、页面组件与配置文件）。生成过程采用流式输出，用户可实时观察 AI 的分析、规划与执行过程，而非等待最终结果。

### 2. 可视化编辑

生成的应用实时渲染展示。用户可进入编辑模式自由选择页面元素，系统自动解析元素的标签、内容与页面路径，并支持通过自然语言与 AI 对话快速修改页面内容与样式，直至达到预期效果。

### 3. 一键部署分享

支持将生成的应用一键部署至云端，自动截取页面封面图并返回可访问地址用于分享；同时支持完整项目源码打包下载，便于本地二次开发与二次部署。

### 4. 企业级管理

提供用户管理、应用管理、系统监控、业务指标监控等后台功能：管理员可设置精选应用，监控 AI 调用情况（请求量、错误率、耗时分布、Token 消耗速率）与系统性能（实例负载、接口耗时、调用拓扑与链路分析），支撑平台的日常运营与容量治理。

以上为核心能力的目标形态；已落地的模块边界见「系统架构」，落地进度见「项目状态与演进」。

## 系统架构

后端采用 Maven 多模块架构，按职责拆分、统一版本管理：

| 模块 | 职责 |
| --- | --- |
| `dayixia-common` | 公共能力：统一响应规范、错误码体系、全局异常处理、国际化消息与跨模块公共契约 |
| `dayixia-cache` | 缓存模块：缓存基础设施自动装配、Caffeine 规格配置与缓存名常量，业务模块引入即用 |
| `dayixia-file-resource` | 文件资源模块：统一管理头像、技能版本包和暂存包的存储、登记与异步清理 |
| `dayixia-ai` | AI 能力：模型渠道与配置、技能及版本、智能体、项目/会话工作区与 AI 运行时 |
| `dayixia-user` | 用户模块：账号、认证鉴权、令牌治理、个人资料、头像与管理端用户管理 |
| `dayixia-server` | 服务入口：启动类、全局配置、跨模块装配与跨领域对话编排（唯一可执行 jar） |

模块依赖与分层见 `docs/architecture/backend-modules.md`，前端分层见 `docs/architecture/frontend-modules.md`，跨模块数据流见 `docs/architecture/key-data-flows.md`；分主题规则集中在 `docs/constraints/`。

前端基于 Vite + React 19 + Ant Design 6，并使用 Ant Design Pro 组件体系（ProComponents 3，ProLayout / ProForm / ProTable 等）搭建中后台界面；组件 API 可通过 `pnpm exec antd info <Component>` 查询。开发环境通过代理与后端联调；数据层默认使用 MySQL + MyBatis-Plus，并支持 SQLite 文件库部署；AI 侧通过 OpenAI 兼容协议接入，可平滑切换 DeepSeek、OpenAI 等模型服务。

## 技术栈

| 端 | 技术 | 版本 |
| --- | --- | --- |
| 后端 | Spring Boot | 4.2.0 |
| 后端 | Spring AI（OpenAI 兼容接口） | 2.1.0 |
| 后端 | MyBatis-Plus | 3.5.19 |
| 后端 | MySQL（默认方言） | 8.x |
| 后端 | SQLite（可选方言，单机文件库） | 3.x |
| 后端 | Lombok | 1.18.48 |
| 后端 | MapStruct | 1.6.3 |
| 后端 | Spring Boot Actuator | 随 Boot 版本 |
| 前端 | React | 19 |
| 前端 | Ant Design | 6 |
| 前端 | Ant Design X（AI 交互组件） | 2.10.0 |
| 前端 | ProComponents（Ant Design Pro 组件体系） | 3.1.16-beta |
| 前端 | Vite | 8.4.1 |
| 前端 | TypeScript | 7.0.2 |
| 前端 | ESLint（代码检查） | 10.16.0 |
| 前端 | typescript-eslint | 8.74.0 |
| 前端 | eslint-plugin-react-hooks（含 React Compiler 诊断） | 7.1.1 |
| 前端 | @ant-design/cli（组件 API 查询） | 6.6.0 |
| 前端 | React Compiler（自动 memo 化） | 已启用 |

### 最低支持版本与命令基线

| 工具 | 最低支持版本 | CLI / CI 基线 | 说明 |
| --- | --- | --- | --- |
| JDK | 21+ | CI 与后端镜像使用 21 | `backend/pom.xml` 的 `java.version` 为 21 |
| Maven | 3.6+ | 后端镜像使用 3.9；CI 使用 runner 自带 Maven | 构建命令统一在 `backend/` 执行 |
| Node.js | 20+ | CI 与前端构建镜像使用 22 | 本地最低 20，CI 以 22 回归 |
| pnpm | 随 Node 20 自带 Corepack 可用 | CI 与前端构建镜像使用 12 | 依赖只用 pnpm 安装并锁定 `pnpm-lock.yaml` |

框架与依赖的实际版本以 `backend/pom.xml`、`frontend/package.json` 为准，不在文档中重复维护。

## 目录结构

```
dayixia-platform/
├── backend/                          # 后端（Maven 多模块）
│   ├── AGENTS.md                     # 后端 AI Agent 约定
│   ├── Dockerfile                    # 多阶段构建镜像：编译层与 JRE 运行层分离，非 root 运行
│   ├── pom.xml                       # 父 POM：版本统一管理
│   ├── dayixia-common/               # 公共能力：统一响应、错误码、全局异常处理
│   ├── dayixia-cache/                # 缓存模块：缓存基础设施自动装配、规格配置与缓存名常量
│   ├── dayixia-file-resource/        # 文件资源模块：统一存储契约、登记与异步清理
│   ├── dayixia-ai/                   # AI 能力：模型、技能、智能体、项目会话与运行时
│   ├── dayixia-user/                 # 用户模块：账号、认证鉴权与用户管理
│   └── dayixia-server/               # 服务入口：启动类、全局配置、跨模块装配与编排
├── frontend/                         # 前端（Vite + React + TS + Ant Design 6）
│   ├── AGENTS.md                     # 前端 AI Agent 约定
│   ├── src/App.tsx                   # ProLayout 外壳与页面入口
│   ├── src/router/navigation.tsx     # 菜单与路由单一来源
│   ├── vite.config.ts                # 开发环境 /api 代理到 8080
│   ├── .env.example                  # 前端环境变量清单（复制为 .env.local）
│   ├── playwright.config.ts          # 端到端测试配置（本地真实后端 + 本机 Chrome）
│   ├── nginx.conf                    # 生产静态资源服务与 /api 反向代理
│   └── package.json
├── docs/
│   ├── architecture/                 # 模块边界、依赖方向、关键数据流
│   ├── constraints/                  # 分主题现行约束
│   ├── apis/                         # 现行接口契约，一个业务模块一份
│   ├── hld/                          # 历史设计快照，落地合并后归档只读
│   ├── demo/                         # 前端原型页面，只确认布局和元素位置
│   └── 项目配置说明.md                # 配置项、环境变量与画像差异说明
├── script/verify-docs.mjs             # 本地/CI 校验现行文档路径、引用与孤儿文档
├── .github/workflows/ci.yml           # 持续集成：后端 MySQL 验证、前端检查/测试/构建、文档校验，失败阻断合并
├── docker-compose.yml                # 一键拉起数据库、后端与前端
├── docker-compose.sqlite.yml         # SQLite 单机部署：无数据库服务，数据落 app-db 卷，单实例
├── .env.example                      # 环境变量样板（复制为 .env 后填写，不入库）
├── sql/init.sql                      # 只建库；建表与种子数据由迁移脚本负责
├── AGENTS.md                         # 仓库级 AI Agent 约定（通用规则）
└── README.md
```

## 快速开始

### 1. 准备数据库

默认方言是 MySQL 8。只需创建数据库，建表与种子数据由迁移脚本在应用启动时自动执行：

```bash
mysql -uroot -p < sql/init.sql
```

后端启动时按 `backend/dayixia-server/src/main/resources/db/migration/` 下的版本脚本校验并迁移；已执行的脚本不可修改（校验和校验会拦截），结构变更一律新增版本。

需要免独立数据库服务时，改用 SQLite 单机文件库：设置 `DB_DIALECT=sqlite` 与 `DB_JDBC_URL=jdbc:sqlite:<数据文件路径>?busy_timeout=5000&journal_mode=WAL`，并把连接池上限设为 1（`DB_POOL_SIZE=1`、`DB_MIN_IDLE=1`）。SQLite 使用独立脚本目录 `db/migration-sqlite/`，版本号与 MySQL 逐一对齐；方言与连接地址不一致时启动直接失败，不会静默连错库。

初始管理员账号由种子脚本写入，用户名 `admin01`、口令 `admin123456`，生产环境用 `SEED_ADMIN_ENABLED=false` 关闭该账号写入，或用 `SEED_ADMIN_PASSWORD_HASH` 注入自定义口令哈希。

### 2. 准备环境变量

复制根目录样板并填写必填项（数据库口令与两个密钥）：

```bash
cp .env.example .env
```

本地直接 `spring-boot:run` 时也可 `export` 同名变量；默认值口径只在 `application.yml` 定义一处，本文不复述取值。完整变量清单见 `.env.example`，说明见 `docs/项目配置说明.md`。

### 3. 启动后端

要求 JDK 21+、Maven 3.6+（最低版本与命令基线见上文）。

```bash
cd backend
mvn -DskipTests -DskipITs install   # 仅首次：安装各模块后启动服务，不能替代提交前验收
mvn -pl dayixia-server spring-boot:run
```

集成验证默认使用 MySQL 容器（需要 Docker 或兼容运行时），启动临时 MySQL 容器并跑完整链路：

```bash
cd backend
mvn -B verify                      # 单元测试 + 集成测试；无容器时集成用例直接失败并提示
```

没有容器运行时也能跑同一批集成用例：把方言切到 SQLite 即可，用例本身不分支：

```bash
cd backend
DB_DIALECT=sqlite \
DB_JDBC_URL='jdbc:sqlite:target/it-dayixia.db?busy_timeout=5000&journal_mode=WAL' \
DB_POOL_SIZE=1 DB_MIN_IDLE=1 mvn -B verify
```

### 4. 启动前端

要求 Node 20+，CI 与构建镜像基线为 Node 22、pnpm 12。开发服务默认端口 `5173`，`/api` 请求代理到后端 `8080`。后端不在 `8080` 时改 `.env.local` 里的 `VITE_API_TARGET`（变量清单见 `frontend/.env.example`）。

```bash
cd frontend
pnpm install
cp .env.example .env.local         # 本地环境变量（.env.local 不入库）
pnpm dev                           # http://localhost:5173
pnpm lint                          # ESLint 检查
pnpm typecheck                      # 独立类型检查（tsc --noEmit，不产出文件）
pnpm test                           # Vitest 单元/组件测试
pnpm build                          # 类型检查并构建产物
```

组件 API 查询（避免凭记忆写错 antd 用法）：

```bash
pnpm exec antd info <Component>    # 查询组件属性/API
```

## 容器化部署

一条命令拉起数据库、后端与前端；前端 Nginx 同时提供静态资源与 `/api` 反向代理，生产为同源部署。

```bash
cp .env.example .env                 # 填写 DB_PASSWORD、JWT_SECRET、AI_CONFIG_SECRET
docker compose up -d --build
curl http://localhost:8080/actuator/health/readiness   # 就绪后访问 http://localhost
```

启动顺序由编排声明：数据库健康 → 后端完成迁移与装配 → 就绪探针通过 → 前端接流量。日志写入 `app-logs` 卷，所有文件资源写入 `app-file-resources` 卷；容器内画像为 `prod`。

不带容器时仍可按「快速开始」的本地流程运行，容器化不强制替换现有部署。

### SQLite 单机部署

单机低配场景可用文件库替代独立数据库服务，编排文件为 `docker-compose.sqlite.yml`（不启动数据库容器）：

```bash
cp .env.example .env                 # 填写 JWT_SECRET、AI_CONFIG_SECRET
docker compose -f docker-compose.sqlite.yml up -d --build
curl http://localhost:8080/actuator/health/readiness
```

数据文件落在独立数据卷 `app-db`（容器内 `/app/data/db/dayixia.db`）；头像、技能版本包与暂存包统一落在 `app-file-resources` 卷。

已知限制（SQLite 官方约束，不是本项目的取舍）：

- **只支持单实例**：SQLite 是单写锁模型，Flyway 在该库上没有并发迁移锁，多实例同时启动会互相干扰。编排把副本数固定为 1，不要用 `--scale` 扩容；需要横向扩容时改用 MySQL 形态。
- **不使用多 schema**：固定单库，也不切换当前 schema。
- **长写事务串行**：技能导入这类长写事务会与其他写请求互斥，按 `busy_timeout` 等待后成功或明确失败，不会静默丢写。

备份用一致性导出（`sqlite3 dayixia.db ".backup <目标文件>"`），不要直接复制正在写入的数据库文件。

## 开发约定

- 根入口与文档路由 → `AGENTS.md`
- 前端范围约定、测试与工具链陷阱 → `frontend/AGENTS.md`
- 后端范围约定、测试与提交前验收 → `backend/AGENTS.md`
- 模块边界与关键数据流 → `docs/architecture/`
- 数据库、认证、文件与沙箱、编码、前端样式、部署、契约文档 → `docs/constraints/`

改动对应端代码前先读上述入口，不在 README 重复维护细则。`docs/hld/` 是历史设计快照，归档后只读；现行约束以 `docs/architecture/`、`docs/constraints/`、`docs/apis/` 为准。本地可用 `node script/verify-docs.mjs` 校验现行文档路径与入口引用。

## 环境变量

完整清单、默认值和画像差异见根目录 `.env.example` 与 `docs/项目配置说明.md`。默认值以配置文件为唯一来源，README 不复述取值。

## 项目状态与演进

已落地 monorepo 多模块后端、Vite + React 前端、用户模块（账号、JWT Cookie 认证、令牌治理、个人资料、头像与管理端用户管理）、缓存模块、统一文件资源模块（存储、登记与异步清理）、AI 基础设施（模型渠道与配置、密钥加密、连通性测试、技能及版本、智能体、项目/会话工作区、对话与工具调用）、数据库迁移与 MySQL/SQLite 双方言部署、集成测试基座、健康检查/日志/请求标识与容器化编排。

仍在演进的能力包括：更完整的代码生成与运行沙箱、可视化编辑、一键部署与分享、运营监控与管理后台增强。新增或调整现行行为约束时更新 `docs/architecture/`、`docs/constraints/` 与 `docs/apis/`，不再回改已归档的 `docs/hld/`。

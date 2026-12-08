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

## 系统架构

后端采用 Maven 多模块架构，按职责拆分、统一版本管理：

| 模块 | 职责 |
| --- | --- |
| `dayixia-common` | 公共能力：统一响应规范、错误码体系、全局异常处理、国际化消息 |
| `dayixia-cache` | 缓存模块：缓存基础设施自动装配、Caffeine 规格配置与缓存名常量，业务模块引入即用 |
| `dayixia-ai` | AI 能力：模型接入、智能体编排与 AI 工作流节点（基于 Spring AI） |
| `dayixia-user` | 用户模块：账号、认证鉴权（JWT）、个人资料、头像上传与管理端用户管理 |
| `dayixia-server` | 服务入口：启动类、全局配置、跨模块装配（唯一可执行 jar） |

前端基于 Vite + React 19 + Ant Design 6，并使用 Ant Design Pro 组件体系（ProComponents 3，ProLayout / ProForm / ProTable 等）搭建中后台界面；组件 API 可通过 `pnpm exec antd info <Component>` 查询。开发环境通过代理与后端联调；数据层使用 MySQL + MyBatis-Plus；AI 侧通过 OpenAI 兼容协议接入，可平滑切换 DeepSeek、OpenAI 等模型服务。

## 技术栈

| 端 | 技术 | 版本 |
| --- | --- | --- |
| 后端 | Spring Boot | 4.2.0 |
| 后端 | Spring AI（OpenAI 兼容接口） | 2.1.0 |
| 后端 | MyBatis-Plus | 3.5.19 |
| 后端 | MySQL | 8.x |
| 后端 | Lombok | 1.18.48 |
| 后端 | MapStruct | 1.6.3 |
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

## 目录结构

```
dayixia-platform/
├── backend/                          # 后端（Maven 多模块）
│   ├── AGENTS.md                     # 后端 AI Agent 约定
│   ├── pom.xml                       # 父 POM：版本统一管理
│   ├── dayixia-common/               # 公共能力：统一响应、错误码、全局异常处理
│   ├── dayixia-cache/                # 缓存模块：缓存基础设施自动装配、规格配置与缓存名常量
│   ├── dayixia-ai/                   # AI 能力：Spring AI 模型接入与封装
│   ├── dayixia-user/                 # 用户模块：账号、认证鉴权与用户管理
│   └── dayixia-server/               # 服务入口：启动类、全局配置与跨模块装配
├── frontend/                         # 前端（Vite + React + TS + Ant Design 6）
│   ├── AGENTS.md                     # 前端 AI Agent 约定
│   ├── src/App.tsx                   # ProLayout 外壳与页面入口
│   ├── vite.config.ts                # 开发环境 /api 代理到 8080
│   ├── .env.example                  # 前端环境变量清单（复制为 .env.local）
│   ├── tsconfig.json                 # TypeScript 严格检查
│   ├── eslint.config.js              # 代码检查
│   └── package.json
├── docs/
│   ├── hld/                          # 需求与概要设计文档
│   └── demo/                         # 前端 demo 界面（原型、示例页面）
├── sql/init.sql                      # 只建库；建表与种子数据由迁移脚本负责
├── AGENTS.md                         # 仓库级 AI Agent 约定（通用规则）
└── README.md
```

## 快速开始

### 1. 准备数据库

要求 MySQL 8。只需创建数据库，建表与种子数据由迁移脚本在应用启动时自动执行：

```bash
mysql -uroot -p < sql/init.sql
```

后端启动时按 `backend/dayixia-server/src/main/resources/db/migration/` 下的版本脚本校验并迁移；已执行的脚本不可修改（校验和校验会拦截），结构变更一律新增版本。

初始管理员账号由种子脚本写入，用户名 `admin01`、口令 `admin123456`，生产环境用 `SEED_ADMIN_ENABLED=false` 关闭该账号写入，或用 `SEED_ADMIN_PASSWORD_HASH` 注入自定义口令哈希。

### 2. 启动后端

要求 JDK 17+、Maven 3.6+。

```bash
cd backend
mvn -DskipTests install            # 首次：安装各模块到本地仓库
mvn -pl dayixia-server spring-boot:run
```

集成验证需要容器运行时（Docker 或兼容实现），启动临时 MySQL 容器并跑完整链路：

```bash
cd backend
mvn -B verify                      # 单元测试 + 集成测试；无容器时集成用例直接失败并提示
```

### 3. 启动前端

要求 Node 20+。开发服务默认端口 `5173`，`/api` 请求代理到后端 `8080`。后端不在 `8080` 时改 `.env.local` 里的 `VITE_API_TARGET`（变量清单见 `frontend/.env.example`）。

```bash
cd frontend
pnpm install
cp .env.example .env.local         # 本地环境变量（.env.local 不入库）
pnpm dev                           # http://localhost:5173
pnpm lint                          # ESLint 检查（类型检查由 pnpm build 覆盖）
```

组件 API 查询（避免凭记忆写错 antd 用法）：

```bash
pnpm exec antd info <Component>    # 查询组件属性/API
```

## 开发约定

- 前端（目录分层、React Compiler、antd API 查询等）→ `frontend/AGENTS.md`
- 后端（模块边界、分层与测试规则）→ `backend/AGENTS.md`

改动对应端代码前先读上述文件，不在 README 重复维护细则。

## 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `DB_HOST` | `localhost` | 数据库地址 |
| `DB_PORT` | `3306` | 数据库端口 |
| `DB_NAME` | `dayixia` | 数据库名 |
| `DB_USERNAME` | `root` | 数据库账号 |
| `DB_PASSWORD` | `root` | 数据库密码 |
| `AI_CONFIG_SECRET` | （无） | 模型配置 API Key 的加密主密钥（Base64 编码的 32 字节），缺失或长度不符时启动失败 |
| `JWT_SECRET` | （无） | 登录令牌签名密钥（不少于 32 字符），缺失时启动失败 |
| `STORAGE_LOCAL_ROOT` | `./data/files` | 头像等文件的本地存储根目录 |
| `SEED_ADMIN_ENABLED` | `true` | 是否写入种子管理员账号；生产置 `false`，不落默认口令账号 |
| `SEED_ADMIN_PASSWORD_HASH` | 开发口令哈希 | 种子管理员口令的 BCrypt 哈希；部署环境注入自定义口令时替换 |

## 项目状态与演进

已完成 monorepo 工程骨架、后端多模块拆分、前后端构建链路，以及用户模块（账号、JWT 认证鉴权、个人资料、头像上传、管理端用户管理）与缓存模块（Caffeine 多规格缓存、令牌治理）、数据库迁移（Flyway 版本脚本、启动期校验与基线接入）与集成测试基座（真实 MySQL 容器）。核心 AI 能力将按章节逐步落地：

1. AI 对话与工具调用
2. 代码生成与运行沙箱
3. 可视化编辑
4. 一键部署与分享
5. 运营监控与管理后台

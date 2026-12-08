# AGENTS.md

本文件是仓库级约定，只写与前后端都相关的通用规则。分端细则按目录就近存放：**改动某一端代码前，先读该端的约定文件**。

- 后端（Java / Spring Boot）→ `backend/AGENTS.md`
- 前端（TypeScript / React）→ `frontend/AGENTS.md`

与用户当次明确要求冲突时，以用户要求为准。

## 1. 项目概览

「搭一下」：以 AI 开发实战 + 后端架构设计为核心的企业级 AI 代码生成平台，monorepo 结构，`backend/` 为 Spring Boot 多模块，`frontend/` 为 Vite + React。

依赖版本与技术栈以 `backend/pom.xml`、`frontend/package.json` 及各配置文件为准，本文件不复述版本号。

## 2. 目录职责

| 路径 | 职责 |
| --- | --- |
| `backend/` | Spring Boot 多模块后端，模块划分与硬性规则见 `backend/AGENTS.md` |
| `frontend/` | Vite + React 前端，目录分层与硬性规则见 `frontend/AGENTS.md` |
| `docs/hld` | 需求、设计与接口文档 |
| `docs/demo` | 前端 demo 界面（原型、示例页面）：只界定页面结构与元素位置，不作为样式验收标准 |
| `sql/` | 数据库初始化脚本 |

## 3. 通用规则

- 最小可行改动：不重构未要求重构的代码，不改无关格式，不删除无关代码；每一行改动都应能追溯到需求。
- 不新增未被要求的依赖、抽象层或工具类；标准库或已有依赖能解决就不加新东西。
- 提交信息使用 Conventional Commits（`feat` / `fix` / `chore` / `docs` / `refactor` / `test` + 作用域），一个提交只做一件事。
- 需求与设计文档统一写入 `docs/hld/<专题>/`（01 需求规格、02 概要设计、03 详细设计、05 接口文档）；前端 demo 界面（原型、示例页面）统一写入 `docs/demo/`，不要散落到其他目录。
- 接口文档手工维护在对应专题的 `05-API文档.md`，不引入运行时接口描述组件（如 springdoc / swagger）；接口变更与文档改动放在同一个提交。
- `docs/demo` 原型只用于确认页面布局方式与元素位置；视觉实现以 antd / ProComponents 的设计语言和主题 token 为准，不逐像素复刻原型 CSS。
- 改动文档时保持与实现一致；README 是项目的正式介绍，沿用其口吻与准确性要求。
- 跨端联调改动（接口路径、出入参、错误码）在同一个提交内前后端一起改，不提交「只改一端」的中间态。
# AGENTS.md

仓库级约定，只放前后端共用规则和阅读路由。用户当次明确提出的要求与本文件冲突时，按用户要求做。

## 1. 入口路由

先按改动范围阅读对应端约定，再按任务类型进入专项文档；不要一次读完所有约束。

| 场景 | 必读入口 |
| --- | --- |
| 改后端 | `backend/AGENTS.md` |
| 改前端 | `frontend/AGENTS.md` |
| 查模块边界、依赖方向、跨领域数据流 | `docs/architecture/backend-modules.md`、`docs/architecture/frontend-modules.md`、`docs/architecture/key-data-flows.md` |
| 改文档或接口契约 | `docs/constraints/contracts-and-docs.md`、`docs/apis/` |

## 2. 目录职责

| 路径 | 职责 |
| --- | --- |
| `backend/` | Spring Boot 多模块后端，划分见 `backend/AGENTS.md` |
| `frontend/` | Vite + React 前端，划分见 `frontend/AGENTS.md` |
| `docs/architecture/` | 模块边界、依赖方向、关键数据流 |
| `docs/constraints/` | 分主题的现行详细约束 |
| `docs/apis/` | 现行接口契约，一个业务模块一份 |
| `docs/hld/` | 历史设计快照，落地合并后归档只读 |
| `docs/demo/` | 前端原型页面 |

`docs/hld/` 有冲突时不再作为现行规则；以最新 `docs/architecture/`、`docs/constraints/`、`docs/apis/` 为准。文档位置与归档规则见 `docs/constraints/contracts-and-docs.md`。

## 3. 全局约束

- 只改需求点名的地方。不顺手重构，不动无关格式，不删无关代码；每行改动都要对应需求。
- 不引入没人要求的依赖、抽象层或工具类。标准库或现有依赖够用就不加新的。
- 提交信息使用 Conventional Commits：`feat`、`fix`、`chore`、`docs`、`refactor`、`test` 加作用域；一个提交只做一件事。
- 接口变更与对应契约文档同提交；跨端联调（路径、出入参、错误码）前后端与文档一起改、同提交。

技术栈版本看 `backend/pom.xml`、`frontend/package.json`；最低支持版本和命令行基线见 `README.md`。

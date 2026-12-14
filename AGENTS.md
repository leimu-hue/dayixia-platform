# AGENTS.md

仓库级约定，只放前后端共用的规则。动某一端代码之前，先读那一端的约定文件：

- 后端（Java / Spring Boot）：`backend/AGENTS.md`
- 前端（TypeScript / React）：`frontend/AGENTS.md`

用户当次明确提出的要求与本文件冲突时，按用户的要求做。

## 1. 项目

「搭一下」是 AI 代码生成平台，前后端放在同一个仓库。后端在 `backend/`，Spring Boot 多模块；前端在 `frontend/`，Vite + React。

技术栈和版本看 `backend/pom.xml`、`frontend/package.json` 和各配置文件，这里不重复。

## 2. 目录职责

| 路径 | 职责 |
| --- | --- |
| `backend/` | Spring Boot 多模块后端，模块划分见 `backend/AGENTS.md` |
| `frontend/` | Vite + React 前端，目录分层见 `frontend/AGENTS.md` |
| `docs/hld` | 需求与设计文档，一个专题一个目录 |
| `docs/apis` | 接口契约文档 |
| `docs/demo` | 前端原型页面，定页面结构和元素位置 |
| `sql/` | 数据库初始化脚本 |

## 3. 改代码

- 只改需求点名的地方。不顺手重构，不动无关格式，不删无关代码。每一行改动都要能对应上一条需求。
- 不引入没人要求的依赖、抽象层或工具类。标准库或现有依赖够用就不加新的。

## 4. 写文档

- 需求和设计文档写进 `docs/hld/<专题>/`。
- HLD 是一次性设计快照：专题的实现代码**整体落地并合并**后才算归档，归档后的 HLD 只读，不再修改。只落了实体、Mapper、部分服务等局部代码不算归档，文档仍需按设计补齐。后续优化、行为变更或口径调整必须新建专题 HLD（新目录），在新文档里写清与原专题的关系。
- 前端原型页面写进 `docs/demo/`，不要放到别的目录。
- 接口契约手工写进 `docs/apis/`，一个业务模块一份文件。
- 接口文档只写调用方看得见的契约：URI、请求、响应、错误码、请求头、Cookie。Java 类名、包名、注解、配置项、数据库表名、内部方法不写进文档。
- 原型只用来确认页面布局和元素位置。视觉实现按 antd / ProComponents 的设计语言和主题 token 来，不逐像素复刻原型的 CSS。

## 5. 提交

- 提交信息用 Conventional Commits：`feat`、`fix`、`chore`、`docs`、`refactor`、`test` 加作用域。一个提交只做一件事。
- 接口变更和对应的文档改动放进同一个提交。
- 跨端联调改动（接口路径、出入参、错误码）前后端一起改，放进同一个提交，不提交只改了一端的中间态。

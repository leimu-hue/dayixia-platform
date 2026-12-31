# AGENTS.md（backend）

后端范围入口。先读本文件的后端边界、测试与验收约定，再按任务进入对应专项文档。

## 1. 主题路由

| 任务 | 文档 |
| --- | --- |
| 模块依赖、分包、装配归属 | `docs/architecture/backend-modules.md` |
| 跨模块调用、认证/工作区/导入等数据流 | `docs/architecture/key-data-flows.md` |
| 表结构、迁移、索引、MyBatis、LIKE | `docs/constraints/database.md` |
| Cookie、CSRF、RBAC、加密与跨源安全 | `docs/constraints/auth.md` |
| 工作区路径、远程取源、压缩包、文件资源存储 | `docs/constraints/file-and-sandbox.md` |
| 编码、错误码、i18n、分层、日志、缓存、输入校验 | `docs/constraints/backend-conventions.md` |
| 配置、画像、容器、持久化、运维端点 | `docs/constraints/deployment.md` |
| 接口契约与文档规则 | `docs/constraints/contracts-and-docs.md` |

## 2. 编写与仓库边界

- 后端编写规则以主题文档为准，不在本文件重复维护。
- 前后端共用规则见根 `AGENTS.md`；接口文档落 `docs/apis/`。
- 当前 `mvn` 首个本地启动示例中的 `-DskipTests` / `-DskipITs` 只用于安装模块后启动服务，不能替代提交前验收，也不能用于 CI。

## 3. 测试与夹具

- 测试包与被测主包同构；搬包时测试同批搬，整上下文测试依赖包层级定位启动类。
- 模块内只写不起完整容器的测试：单测、`MockMvcBuilders.standaloneSetup` 切片、`ApplicationContextRunner`。`@SpringBootTest` 和 `*IT` 只放 `server`。
- 行为变更必须补测试，不能只靠手工验证；测试用例不能是空断言或永不失败断言。
- `*IT` 继承 `support/IntegrationTestBase`。它按方言选库：MySQL 分支条件化起真容器，缺容器运行时直接失败、不静默跳过；SQLite 分支连固定路径文件库。`*IT` 只在 `mvn -B verify` 执行，用例本身不按方言分支。
- 这里的“条件化”是按 `dayixia.db.dialect` 选择 Bean，不是按 Docker 是否可用跳过。容器条件必须写在 Bean 定义上，不在方法体判断或返回 `null`；不另加测试方言开关，不使用 `@DynamicPropertySource`。
- 用例间清理由 `backend/dayixia-server/src/test/resources/sql/cleanup.sql` 承担：物理清空业务表，保留迁移历史表与种子管理员 `admin01`，并补回平台渠道种子。新增表必须在该脚本追加清理语句，否则用例间会串数据。
- 测试使用固定测试密钥与测试文件资源目录，不对应真实环境；测试夹具要避免共享可变状态、顺序依赖和不必要的 mock。

## 4. 提交前验收与 CI

改动 Java、资源、POM 或迁移脚本后，执行 `git commit` 前必须跑完验收；全部通过且执行用例数大于 0 才允许提交，任一失败先修复，不得跳过检查提交。

```bash
cd backend
mvn -B clean verify
```

- 禁止用 `-DskipTests`、`-DskipITs`、`-Dmaven.test.skip=true` 绕过验收。
- 没有容器运行时，可切 SQLite 方言在本地跑同一批集成用例（CI 不执行 SQLite 分支）：

```bash
cd backend
DB_DIALECT=sqlite \
DB_JDBC_URL='jdbc:sqlite:target/it-dayixia.db?busy_timeout=5000&journal_mode=WAL' \
DB_POOL_SIZE=1 DB_MIN_IDLE=1 mvn -B clean verify
```

- Windows PowerShell 先设置 `$env:DB_DIALECT='sqlite'` 等同名环境变量，再执行 `mvn -B clean verify`。
- 只改文档、不涉及后端代码时可不跑。

# AGENTS.md（backend）

## 1. 模块边界

- 依赖方向固定为：
  - `server → ai / user / file-resource / common`
  - `ai / user → common + file-resource 的 api 契约`
  - `file-resource → common`
  - `cache → common`
  - 业务模块可按需引入 `cache`，但 `cache` 禁止依赖 `ai / user / file-resource / server`。
- 跨模块只引用契约：`common` 可直接使用，`file-resource` 只依赖其 `api` 包，其余业务模块只能引用对方 `api` 目录下的资源，不得引用 `impl`、`service` 等内部包。
- 配置值放 `server` 的 `application.yml`，模块不带 yml 片段。`@ConfigurationProperties` 类跟模块走。
- 多模块装配和全局基础设施放 `server`，包括分页拦截器、`LikeEscapeInterceptor`、全局 `AuditMetaObjectHandler`。模块的 `persistence` 只放本模块 Mapper 扫描，不定义 `MetaObjectHandler`。模块级 `persistence` 是装配落点，不放业务代码。
- 包按职责归：契约进 `api`；实现了 `api` 接口的进 `impl`，框架契约可再分层到 `impl/{security,storage}/{关注点}`；没有接口的具体类进 `service`。不要 `impl/support`、`impl/tool`，支撑件只留一层。
- 单领域模块按层分包，多领域模块先分领域再分层，同一模块别混用。
- 测试包跟被测主包同构。搬包时测试同批搬，整上下文测试要靠包层级定位启动类。

## 2. 编码

- 先拒绝非法输入，主流程保持平直。不写空 `catch`，不 `printStackTrace`，不吞异常。
- 错误码进 `ErrorCode`。跨模块错误码进 `common`，模块专属错误码进模块 `api`。给用户看的文案走 i18n，代码里禁止硬编码中文。
- 日志写英文、参数化，异常对象放最后。不记密码、Token、密钥。
- Controller 只管 HTTP 出入参。业务规则和事务边界在 Service。外部输入在边界校验。
- 实体只承载表数据和本行自身的派生判断，不碰 I/O，不注入协作者，不抛业务异常，比如 `AiModel#isDefaultModel`。要用到别的实体状态或配置策略的逻辑，留在 Service。
- 跨模块常量进 `common` 的 `Constants`，单模块常量留在使用处。
- 枚举列用枚举承载加 `@EnumValue`。不用 `0/1`、`"user"` 字面量，也不用 `STATUS_*` / `DEFAULT_*` 常量。跨模块枚举进 `common.enums`，模块专属的进 `api/enums`。对外出入参仍用基本类型，边界上用 `code()` / `ofCode()` 转换。例外是 `is_deleted` 和逗号分隔的多值列。
- 不硬编码账号、密钥、URL。

## 3. 数据

- 表名小写下划线。表必须带审计字段：`create_user_id`、`update_user_id`、`create_time`、`update_time`、`is_deleted`。删除走逻辑删除。SQL 参数化，用 `#{}`。
- 审计字段默认由 `server` 的全局 `AuditMetaObjectHandler` 自动填充，模块不得再定义 `MetaObjectHandler`。业务代码不手写更新时间与操作人。除非必要，不允许绕过 `AuditMetaObjectHandler` 去更新用户、时间信息；例外仅限操作人不是当前登录态，例如登录记录账号本人、定时任务或系统回收固定记 0，或手写 SQL 无法自动填充的场景，且应封装在 Mapper 语义方法中显式写入并注释原因。
- SQL 用标准语法表达语义，不靠某个数据库的隐式默认行为。方言差异，包括分页语法、迁移脚本等，由部署底座显式配置。
- LIKE 关键字交给 `server` 的 `LikeEscapeInterceptor` 统一处理。Mapper 里不手拼 `%`，不手写 `replace` 转义，不自加 `ESCAPE`。LIKE 参数统一通过框架约定的 `LikeParam` 或参数标记传入，拦截器按参数类型/注解识别，不解析 SQL。未标记的 LIKE 参数按违规处理；确需数据库原生 `ESCAPE` 的，必须走白名单并在 Mapper 注释原因。
- 索引命名 `uk_{表}_{列}` / `idx_{表}_{列}`，多列按建索引的顺序用下划线连接。索引名不得超过数据库限制，MySQL 不超过 64 字符；超长时使用确定性缩写并保持全局唯一，由迁移脚本评审。代码不解析唯一索引名去区分冲突字段，唯一冲突统一兜底通用冲突码。
- 唯一索引必须显式考虑逻辑删除后的复用策略。禁止仅用 `(业务列, is_deleted)` 作为唯一键，因为多条已删除记录会冲突。应采用删除令牌列、删除时改写业务列等明确方案，并在迁移脚本注释中说明。
- 表结构的唯一来源是 Flyway 脚本，按方言分目录。
- 方言由 `dayixia.db.dialect` 显式声明。
- `spring.sql.init.mode=never` 是硬约定。不要加 `schema.sql`、`data.sql` 这类应用侧初始化脚本，否则和迁移形成双来源。本地建库只跑仓库根的 `sql/init.sql`，它只建库。
- 新增表要在测试清理脚本中追加清理语句，否则集成用例之间会串数据。清理脚本按方言分目录维护，例如 `test/resources/sql/{dialect}/cleanup.sql`；如保持单文件，必须只包含 MySQL 与 SQLite 都兼容的语句。

## 4. 测试

- 模块内只写不起完整容器的测试：单测、`MockMvcBuilders.standaloneSetup` 切片、`ApplicationContextRunner`。`@SpringBootTest` 和 `*IT` 只放 `server`。
- 行为变更必须补测试，不能只靠手工验证；验收时确认执行用例数大于 0，不接受「0 tests」当通过。
- `*IT` 继承 `support/IntegrationTestBase`。它按方言选库：MySQL 分支条件化起真容器，缺容器运行时直接失败，不静默跳过；SQLite 分支连固定路径的文件库。`*IT` 只在 `mvn -B verify` 执行，用例本身不按方言分支。这里的“条件化”指按 `dayixia.db.dialect` 选择 Bean，不是按 Docker 是否可用跳过。
- 容器条件必须写在 Bean 定义上。不要在方法体里判断或返回 `null`，连接细节照样会覆盖配置地址。也不要另加测试方言开关，不要用 `@DynamicPropertySource`，它优先级最高，会盖掉环境变量。

## 5. 提交前验收

改动后端代码后、执行 `git commit` 前必须跑完验收；全部通过且执行用例数大于 0 才允许提交，任一失败先修复，不得跳过检查提交。

```bash
cd backend
mvn -B clean verify
```

- 禁止用 `-DskipTests`、`-DskipITs`、`-Dmaven.test.skip=true` 绕过验收。
- 没有容器运行时（Docker 不可用），改用 SQLite 方言跑同一批集成用例：

```bash
cd backend
DB_DIALECT=sqlite \
DB_JDBC_URL='jdbc:sqlite:target/it-dayixia.db?busy_timeout=5000&journal_mode=WAL' \
DB_POOL_SIZE=1 DB_MIN_IDLE=1 mvn -B clean verify
```

- Windows PowerShell 先设置 `$env:DB_DIALECT='sqlite'` 等同名环境变量，再执行 `mvn -B clean verify`。
- 只改文档、不涉及后端代码时可不跑；动了 Java、资源、POM 或迁移脚本就必须验收。

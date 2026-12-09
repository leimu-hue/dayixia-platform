# AGENTS.md（backend）

模块划分、包内文件、POM 配置、命令都能从代码读出，此处只写**推导不出来的规则与坑**。

## 1. 模块边界

- 依赖方向 `server → ai / user → common`；`cache` 由业务模块按需引入（当前 `user`），禁止反向。
- 跨模块只用 `api` 契约：`server` 不直接依赖任何 `impl` 包，`impl` 靠启动类组件扫描进入。
- 配置值只放 `server` 的 `application.yml`，模块不带 yml 片段；`@ConfigurationProperties` 类跟模块走。
- 多模块协同的装配与全局基础设施（分页拦截器等）放 `server`；模块 `persistence` 只装本模块 Mapper 扫描与 `MetaObjectHandler`。
- 包归属：契约进 `api`；有 `api` 接口的实现进 `impl`（框架契约可再分层 `impl/{security,storage}/{关注点}`），无接口的具体类进 `service`；禁止 `impl/support`、`impl/tool`，支撑件只有一层。
- 单领域模块按层分包，多领域模块先领域后分层，同一模块不混用；模块级 `persistence` 属装配落点，不放业务。
- 测试包与被测主包同构，搬包必须同批搬测试（整上下文测试靠包层级定位启动类）。

## 2. 编码

- 守卫式写法：先拒绝非法输入，主流程平直；不写空 `catch`、`printStackTrace`，不吞异常。
- 错误码进 `ErrorCode`；用户可读文案走 i18n，不在代码里硬编码中文。
- 日志英文、参数化，异常对象放最后；不记密码、Token、密钥。
- Controller 只做 HTTP 出入参；业务规则与事务边界在 Service；外部输入在边界校验。
- 实体只承载表数据与「本行自身」的派生判断（无 I/O、无注入协作者、不抛业务异常，如 `AiModel#isDefaultModel`）；需要其他实体状态或配置策略的逻辑留 Service。
- 跨模块常量进 `common` 的 `Constants`，单模块常量留使用处。
- 枚举列用枚举承载 + `@EnumValue`：禁 `0/1`、`"user"` 字面量与 `STATUS_*` / `DEFAULT_*` 常量；跨模块枚举进 `common.enums`，模块专属进 `api/enums`；对外出入参仍用基本类型，边界用 `code()` / `ofCode()` 转换。例外：`is_deleted`、逗号分隔多值列。
- 禁硬编码账号、密钥、URL。

## 3. 数据

- 表小写下划线命名，必含审计字段（`create_user_id`、`update_user_id`、`create_time`、`update_time`、`is_deleted`）；删除走逻辑删除；SQL 参数化（`#{}`）。
- SQL 用标准语法表达语义，不依赖单一数据库的隐式默认行为；方言差异（分页语法、迁移脚本等）由部署底座显式配置。
- LIKE 关键字由 `server` 的 `LikeEscapeInterceptor` 统一处理。禁止在 Mapper 里手拼 `%`、手写 `replace` 转义或自加 `ESCAPE`；手写其他 ESCAPE 子句的 LIKE 不参与注入与转义。
- 索引命名 `uk_{表}_{列}` / `idx_{表}_{列}`，多列按建索引顺序下划线连接；代码不解析唯一索引名区分冲突字段，唯一冲突统一兜底通用冲突码。
- 结构唯一来源是 Flyway 脚本，按方言分目录。
- 方言由 `dayixia.db.dialect` 显式声明。
- `spring.sql.init.mode=never` 是硬约定：不要再加 `schema.sql` / `data.sql` 之类的应用侧初始化脚本，否则与迁移形成双来源漂移；本地建库只跑仓库根 `sql/init.sql`（仅建库）。
- 新增表同步在 `test/resources/sql/cleanup.sql` 追加清理语句，否则集成用例间数据污染。

## 4. 测试

- 模块内只写不启动完整容器的测试（单测、`MockMvcBuilders.standaloneSetup` 切片、`ApplicationContextRunner`）；`@SpringBootTest` 只放 `server`。
- 行为变更必须补测试，交付前实际运行并确认执行用例数 > 0，不接受「0 tests」冒充通过。
- `*IT` 继承 `support/IntegrationTestBase`（按方言选库：MySQL 分支条件化创建真实容器，缺容器运行时即失败、不静默跳过；SQLite 分支连固定路径文件库），只在 `mvn -B verify` 执行；用例本身不按方言分支。容器条件必须放在 Bean 定义层，不得在方法体内判断或返回 `null`，否则连接细节仍会覆盖配置地址。不要引入独立测试方言开关，也不要使用 `@DynamicPropertySource`（它优先级最高，会盖掉环境变量）。

## 5. 坑

- 父 POM 的注解处理配置（`<proc>full</proc>` + `lombok` / `mapstruct-processor` / `lombok-mapstruct-binding` 三条 processor path）不能删：JDK 23+ 默认关闭注解处理，删了 Lombok 与 MapStruct 全失效。
- 改包名后必须 `mvn clean test`：增量编译会复用陈旧 class，出现「BUILD SUCCESS 但运行期 `NoClassDefFoundError`」。

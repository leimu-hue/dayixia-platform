# AGENTS.md（backend）

模块划分、包内文件、POM 配置、命令都能从代码里读出来。这里只写推不出来的规则和坑。

## 1. 模块边界

- 依赖方向是 `server → ai / user / file-resource`、`ai / user → common + file-resource 的 api 契约`、
  `file-resource → common`。`cache` 由业务模块按需引入，当前只有 `user`，不许反向。
- 跨模块只走 `api` 契约。`ai`、`user` 只依赖 `dayixia-file-resource` 的 `api` 包；`server` 不直接依赖任何 `impl` 包，`impl`
  靠启动类的组件扫描进来。
- 配置值只放 `server` 的 `application.yml`，模块不带 yml 片段。`@ConfigurationProperties` 类跟模块走。
- 多模块的装配和全局基础设施（分页拦截器等）放 `server`。模块的 `persistence` 只放本模块 Mapper 扫描和 `MetaObjectHandler`。
- 包按职责归：契约进 `api`；实现了 `api` 接口的进 `impl`，框架契约可再分层到 `impl/{security,storage}/{关注点}`；没有接口的具体类进
  `service`。不要 `impl/support`、`impl/tool`，支撑件只留一层。
- 单领域模块按层分包，多领域模块先分领域再分层，同一模块别混用。模块级 `persistence` 是装配落点，不放业务代码。
- 测试包跟被测主包同构。搬包时测试同批搬，整上下文测试要靠包层级定位启动类。

## 2. 编码

- 先拒绝非法输入，主流程保持平直。不写空 `catch`，不 `printStackTrace`，不吞异常。
- 错误码进 `ErrorCode`。给用户看的文案走 i18n，代码里不硬编码中文。
- 日志写英文、参数化，异常对象放最后。不记密码、Token、密钥。
- Controller 只管 HTTP 出入参。业务规则和事务边界在 Service。外部输入在边界校验。
- 实体只承载表数据和本行自身的派生判断，不碰 I/O，不注入协作者，不抛业务异常，比如 `AiModel#isDefaultModel`
  。要用到别的实体状态或配置策略的逻辑，留在 Service。
- 跨模块常量进 `common` 的 `Constants`，单模块常量留在使用处。
- 枚举列用枚举承载加 `@EnumValue`。不用 `0/1`、`"user"` 字面量，也不用 `STATUS_*` / `DEFAULT_*` 常量。跨模块枚举进
  `common.enums`，模块专属的进 `api/enums`。对外出入参仍用基本类型，边界上用 `code()` / `ofCode()` 转换。例外是 `is_deleted`
  和逗号分隔的多值列。
- 不硬编码账号、密钥、URL。

## 3. 数据

- 表名小写下划线。表必须带审计字段：`create_user_id`、`update_user_id`、`create_time`、`update_time`、`is_deleted`。删除走逻辑删除。SQL
  参数化，用 `#{}`。
- 审计字段默认由 `AuditMetaObjectHandler` 自动填充，业务代码不手写更新时间与操作人。除非必要，不允许绕过
  `AuditMetaObjectHandler` 去更新用户、时间信息；例外仅限操作人不是当前登录态（如登录记录账号本人、定时任务或系统回收固定记 0）或手写 SQL
  无法自动填充的场景，且应封装在 Mapper 语义方法中显式写入并注释原因。
- SQL 用标准语法表达语义，不靠某个数据库的隐式默认行为。方言差异（分页语法、迁移脚本等）由部署底座显式配置。
- LIKE 关键字交给 `server` 的 `LikeEscapeInterceptor` 统一处理。Mapper 里不手拼 `%`，不手写 `replace` 转义，不自加 `ESCAPE`
  。自己写了 ESCAPE 子句的 LIKE 不参与注入和转义。
- 索引命名 `uk_{表}_{列}` / `idx_{表}_{列}`，多列按建索引的顺序用下划线连接。代码不解析唯一索引名去区分冲突字段，唯一冲突统一兜底通用冲突码。
- 表结构的唯一来源是 Flyway 脚本，按方言分目录。
- 方言由 `dayixia.db.dialect` 显式声明。
- `spring.sql.init.mode=never` 是硬约定。不要加 `schema.sql`、`data.sql` 这类应用侧初始化脚本，否则和迁移形成双来源。本地建库只跑仓库根的
  `sql/init.sql`，它只建库。
- 新增表要在 `test/resources/sql/cleanup.sql` 里追加清理语句，否则集成用例之间会串数据。

## 4. 测试

- 模块内只写不起完整容器的测试：单测、`MockMvcBuilders.standaloneSetup` 切片、`ApplicationContextRunner`。`@SpringBootTest`
  只放 `server`。
- 行为变更必须补测试。交付前实际跑一遍，确认执行用例数大于 0，不接受「0 tests」当通过。
- `*IT` 继承 `support/IntegrationTestBase`。它按方言选库：MySQL 分支条件化起真容器，缺容器运行时直接失败，不静默跳过；SQLite
  分支连固定路径的文件库。`*IT` 只在 `mvn -B verify` 执行，用例本身不按方言分支。
- 容器条件必须写在 Bean 定义上。不要在方法体里判断或返回 `null`，连接细节照样会覆盖配置地址。也不要另加测试方言开关，不要用
  `@DynamicPropertySource`，它优先级最高，会盖掉环境变量。

## 5. 坑

- 父 POM 的注解处理配置不能删：`<proc>full</proc>` 加 `lombok`、`mapstruct-processor`、`lombok-mapstruct-binding` 三条
  processor path。JDK 23+ 默认关闭注解处理，删了 Lombok 和 MapStruct 直接失效。
- 改包名后跑 `mvn clean test`。增量编译会复用旧 class，出现「BUILD SUCCESS 但运行期 `NoClassDefFoundError`」。

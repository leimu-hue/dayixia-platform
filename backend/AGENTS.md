# AGENTS.md（backend）

## 1. 模块职责

| 路径                       | 职责                                  |
|--------------------------|-------------------------------------|
| `backend/dayixia-common` | 公共能力：统一响应、错误码、全局异常、国际化消息            |
| `backend/dayixia-cache`  | 缓存模块：缓存基础设施自动装配、规格配置、缓存名常量，业务模块引入即用 |
| `backend/dayixia-ai`     | AI 能力：Spring AI 模型接入、智能体与工作流封装      |
| `backend/dayixia-user`   | 用户模块：账号、认证鉴权、个人资料、头像上传与管理端用户管理      |
| `backend/dayixia-server` | 服务入口：启动类、全局配置、跨模块装配（唯一可执行 jar）      |

依赖方向：`dayixia-server → dayixia-ai / dayixia-user → dayixia-common`；缓存基础设施 `dayixia-cache` 由业务模块按需引入（当前
`dayixia-user → dayixia-cache`），禁止反向依赖。

## 2. 模块边界口径

- 业务接口（Controller）与出入参契约跟领域走，放在所属模块内；`dayixia-server` 不放业务接口，也不直接依赖任何模块的 `impl`
  包，跨模块只依赖 `api` 契约。
- 配置值放 `dayixia-server` 的 `application.yml`；`@ConfigurationProperties` 类跟模块走，模块不自带 yml 片段。
- 需要同时依赖多个模块才能成立的装配，以及全局基础设施（如 MyBatis-Plus 分页拦截器），放 `dayixia-server`；模块内只保留本模块的
  Mapper 扫描与领域配置。
- 测试分层：模块内只写不启动 Spring 容器的测试（单元测试、`MockMvcBuilders.standaloneSetup` 切片测试）；`@SpringBootTest`
  等整上下文测试只放 `dayixia-server`。`spring-boot-starter-test` 各模块以 `test` scope 自持——不进产物、不传递给下游。

## 3. 包结构约定

分包轴按「模块内领域数量」二选一，不在同一模块里混用：

- 单领域模块（如 `dayixia-user`）：
  `com.dayixia.{模块}/{api,config,converter,domain,entity,service,impl,mapper,persistence,web}`。
- 多领域模块（如 `dayixia-ai`）：先领域后分层 `com.dayixia.ai/{domain}/...`，领域专属的 `config` / `support` / `tool`
  放领域内，模块级 `config` 只放全局配置。

包职责与禁区：

| 包                      | 允许放                                            | 不允许放                    |
|------------------------|------------------------------------------------|-------------------------|
| `api`                  | 跨模块契约：接口、出入参 DTO、枚举、注解                         | 实现、Spring 装配、SQL        |
| `impl`                 | `api` 接口的实现；`impl/{security,storage}` 这类框架契约实现 | 无接口的具体业务服务              |
| `service`              | 无接口的具体业务服务及其私有协作者                              | 跨模块契约（先在 `api` 定义接口）    |
| `web`                  | Controller、参数解析（`web/support`）                 | 业务规则                    |
| `domain`               | 无框架依赖的值对象                                      | 表映射（归 `entity`）         |
| `entity`               | 表映射与本行派生判断                                     | I/O、协作者注入、业务异常          |
| `converter` / `mapper` | MapStruct 转换 / MyBatis-Plus Mapper             | 业务判断                    |
| `config`               | 模块级全局配置与 `@ConfigurationProperties`            | 单领域专属配置（下沉到领域 `config`） |
| `persistence`          | `@MapperScan` 装配、`MetaObjectHandler`           | 业务代码                    |
| `support` / `tool`     | 无状态工具、编解码、清理器；**只允许一层**                        | 有状态服务、工具嵌套 `support`    |

硬性规则：

- `impl` 与 `service` 的判据是「有没有 `api` 接口」：有接口 → `impl`；纯具体类 → `service`。禁止在 `impl` 里新增无接口的类。
- 禁止 `impl/support`、`impl/tool` 这类二级支撑包；支撑件直接放领域的 `support` / `tool`，同类能力不出现两个落点。
- 包名与 artifactId 一一对应：`dayixia-{name}` → `com.dayixia.{name}`（`dayixia-server` → `com.dayixia.server`）。
- 测试包与被测主包同构，搬包必须同批搬测试（整上下文测试的启动类定位依赖这条）。
- `com.dayixia` 下所有包都在启动类 `scanBasePackages` 与 `@ConfigurationPropertiesScan` 覆盖范围内；新增包不需要改启动类，但改了包必须确认
  Bean 未被扫丢。

## 4. 命令

```bash
cd backend
mvn -DskipTests -DskipITs install    # 首次或改动 common/ai 后：安装各模块到本地仓库（集成用例需容器）
mvn -pl dayixia-server spring-boot:run
mvn -B -DskipTests package           # 提交前构建
mvn -B test                          # 有行为变更时（单元 + 切片测试，不启动容器）
mvn -B verify                        # 需要集成验证时（需容器运行时，跑 *IT）
```

## 5. 硬性规则

- 遵循守卫式写法：先拒绝非法输入，正常流程保持平直；不写空 `catch`、`printStackTrace`，不吞异常。
- 错误码集中声明在 `ErrorCode` 枚举；面向用户的消息走 i18n（`messages*.properties`），禁止在代码中硬编码中文提示。
- 日志一律英文、参数化，异常对象放最后一个参数；不记录密码、Token、API Key 等敏感信息。
- Controller 只做 HTTP 入参/出参，不写业务规则；事务边界在 Service；外部输入在边界处校验。
- 实体（`entity` 包）只承载表数据与「本行数据自身的派生判断」：无副作用、无 I/O、不抛业务异常的方法可以进实体（如
  `AiChannel#isApiKeyConfigured`、`AiModel#isDefaultModel`、`AiModel#isEnabled`、`SysUser#isNormal`
  ）；依赖注入协作者、错误码、日志，或需要其他实体状态 / 配置策略的逻辑必须留在 Service。
- 跨模块共用的全局常量放 `dayixia-common` 的 `Constants`（如分页口径），不各模块重复定义；只在单个模块内使用的常量留在使用处，不向
  common 堆积。
- 实体的枚举列用枚举承载，禁止 `0/1`、`"user"` 这类字面量与 `STATUS_*` / `DEFAULT_*` 常量：库值字段用 `@EnumValue`
  标注，库值变化只改枚举；跨模块共用的枚举（`EnabledStatus`、`YesNo`）放 `dayixia-common` 的 `enums` 包，模块专属的放本模块
  `api/enums`。对外出入参仍用 API 文档的基本类型（`Integer` / `String`），在边界用 `code()` / `ofCode()` 转换。例外：
  `is_deleted`（由 `@TableLogic` 托管）与逗号分隔多值列（如模型模态）。
- 配置通过 `application.yml` + 环境变量或 `@ConfigurationProperties` 管理，禁止硬编码账号、密钥、URL。
- 新增表：小写下划线命名，必含审计字段（`create_user_id`、`update_user_id`、`create_time`、`update_time`、`is_deleted`
  ），业务删除走逻辑删除，SQL 必须参数化（MyBatis `#{}`）。
- 索引命名固定为 `uk_{表名}_{列名}` / `idx_{表名}_{列名}`，多列按建索引顺序以下划线连接（如 `uk_sys_user_username`、
  `idx_ai_model_channel_status_sort`）：索引名全局可读、跨表不重名。业务代码不解析唯一索引名来区分冲突字段，唯一约束冲突统一兜底为通用冲突码。
- 表结构唯一来源是 `dayixia-server/src/main/resources/db/migration/` 的迁移脚本；应用侧不再自动建表（
  `spring.sql.init.mode=never`）。新增表或改列一律新增 `V{递增序号}__{snake_case_描述}.sql`
  ，已执行脚本只读（校验和校验会拦截修改）；破坏性变更拆为「加列（带默认值）→ 回填 → 删列」各自独立版本；种子数据与结构变更分离、可重复执行。
- 新增表必须同步在 `dayixia-server/src/test/resources/sql/cleanup.sql` 追加清理语句，否则集成用例间数据污染。
- 行为变更必须同步补测试（JUnit 5 + Mockito + AssertJ），交付前实际运行并确认执行用例数 > 0，不能用「0 tests」冒充通过。整上下文验证写
  `*IT`（继承 `support/IntegrationTestBase`），只在 `mvn -B verify` 阶段经真实 MySQL 容器执行；缺少容器运行时即失败，不静默跳过。
- 不要删除或改动父 POM 中的注解处理配置（`<proc>full</proc>`、`lombok` / `mapstruct-processor` /
  `lombok-mapstruct-binding` 三条 processor path）：JDK 23+ 默认关闭注解处理，删了 Lombok 与 MapStruct 都会失效。

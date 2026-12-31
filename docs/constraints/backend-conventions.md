# 后端编码与接口约定

## 分层职责

- Controller 只管 HTTP 出入参绑定与响应包装，不写业务分支、不注入 Mapper、不手拼 SQL、不 `try-catch` 后手拼错误响应。
- 业务规则和事务边界在 Service；`@Transactional` 内不捕获异常后吞掉不回滚；不把 Servlet/HTTP 对象带进业务层。
- 外部输入在边界校验：接口请求模型使用 record 与 Jakarta Validation（`@Valid`、`@NotBlank`、`@Size`、`@Max` 等），控制器请求体加 `@Valid`；能用 Bean Validation 注解表达的约束必须写在请求模型上，不得在紧凑构造器或 Service 中重复手写校验；紧凑构造器只做归一化（如 `trim`/`strip`）或跨字段、依赖业务状态的补充校验，不依赖调用方自觉。
- 请求体大小与字段长度分层限制：网关层（Nginx `client_max_body_size`）先拒绝明显超大请求；应用层自定义 Filter 对已知长度 JSON 检查 `Content-Length`；解析层通过 `spring.jackson.factory.constraints.read.max-string-length` 与 `max-document-length` 兜底未知长度请求；DTO 层用 Bean Validation 注解做业务字段级限制（如消息正文去空白后的 UTF-8 字节数用带 `@Max` 的只读属性校验，不在业务层手写字节数判断）。
- 出参使用 VO 或契约模型，不直接返回实体；敏感字段不得出现在出参中；密码等内部字段默认不查询。
- 实体与出入参转换统一放 MapStruct 转换器，显式忽略敏感字段，写清空值语义，枚举与基本类型转换走具名方法。
- 实体只承载本行数据与本行派生判断，不碰 I/O、不注入协作者、不抛业务异常，见 `docs/constraints/database.md`。

## 错误码与国际化

- 业务异常统一使用 `BusinessException(ErrorCode)`，未知异常交给全局异常处理器；对外不暴露堆栈与服务器路径。
- 错误码进 `ErrorCode`：跨模块错误码进 `common`，模块专属错误码进模块 `api`。
- 新增或修改错误码时，必须同时补齐默认语言 `messages.properties` 与 `messages_zh_CN.properties` 的同名 key，key 与枚举名严格一致，占位符个数与异常参数匹配。
- 给用户看的文案走国际化，代码里禁止硬编码用户可见中文。
- 业务代码统一通过 `com.dayixia.common.i18n.MessageHelper` 解析国际化文案，禁止直接注入或调用 `MessageSource`；未命中词条时错误码回落枚举名、普通 key 回落 key 本身，需要本地兜底文案时显式使用 fallback 方法。
- 非错误码消息 key 统一登记在 `com.dayixia.common.i18n.MessageKeys`（含工具说明等模板 key 的生成方法），业务代码禁止书写消息 key 字面量；错误码消息 key 继续沿用 `ErrorCode` 枚举名。新增 key 必须同时补齐中英文词条并保持占位符一致。
- 集成测试断言响应中的中文文案时必须显式携带 `Accept-Language: zh-CN` 请求头：MockMvc 默认按英文解析，文案随请求语言变化，不能依赖 JVM 默认 locale 或中文断言碰巧通过。
- 统一响应和分页结构直接复用公共封装，分页走统一请求参数与结果对象。

## 字符串操作

- 字符串判空、空白判断、比较、去空白、默认值等操作，只要能使用 `org.apache.commons.lang3.StringUtils` 的已有方法，就必须使用该工具类，不得手写等价判断。
- 典型场景：用 `StringUtils.isBlank` / `isNotBlank` 替代 `str == null || str.trim().isEmpty()`；用 `StringUtils.isEmpty` / `isNotEmpty` 替代 `str == null || str.isEmpty()`；用 `StringUtils.equals`、`trimToEmpty`、`defaultIfBlank` 等替代等价的手写逻辑。
- 优先使用语义最贴合需求的方法，并注意区分 `isEmpty`（不处理空白）与 `isBlank`（同时处理空白字符）的差异，不因套用工具方法改变原业务语义。

## 枚举与常量

- 枚举列用枚举承载并加 `@EnumValue`，不用 `0/1`、字符串字面量或 `STATUS_*` / `DEFAULT_*` 常量；例外是 `is_deleted` 和逗号分隔多值列。
- 跨模块枚举放 `common.enums`，模块专属枚举放 `api/enums`。
- 对外出入参使用基本类型，在边界用 `code()` / `ofCode()` 转换。
- 跨模块常量进 `common`，单模块常量留在使用处；不硬编码账号、密钥、URL。

## 健壮性与缓存

- 先拒绝非法输入，主流程保持平直；不写空 `catch`，不 `printStackTrace`，不吞异常。
- 流、连接、输入输出流使用 try-with-resources 或等价可靠释放方式。
- 外部调用（模型渠道、GitHub、文件/远程服务）必须有超时与失败降级，异常翻译为对应错误码的业务异常。
- 日志使用英文、参数化占位符，异常对象放最后；敏感信息的脱敏要求见 `docs/constraints/auth.md` 与 `docs/constraints/file-and-sandbox.md`。
- 缓存注解与失效成对出现，key 与缓存名常量一致；凭证类查询不走缓存。
- 不新增无需求依赖、抽象层或工具类；标准库或现有依赖够用就不加新的。

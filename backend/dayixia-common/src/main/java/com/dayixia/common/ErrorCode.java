package com.dayixia.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务错误码。
 *
 * <p>枚举名即国际化消息键（messages*.properties 的 key 与枚举名一一对应），
 * 数字码与 HTTP 状态见各模块 docs/hld/*-后端/05-API文档.md 的全局响应码表。
 */
@Getter
public enum ErrorCode {

    /**
     * 成功。
     */
    SUCCESS(0, HttpStatus.OK),
    /**
     * 参数校验失败。
     */
    PARAM_INVALID(40001, HttpStatus.BAD_REQUEST),
    /**
     * 文件类型不支持。
     */
    FILE_TYPE_NOT_SUPPORTED(40002, HttpStatus.BAD_REQUEST),
    /**
     * 文件大小超过限制。
     */
    FILE_SIZE_EXCEEDED(40003, HttpStatus.BAD_REQUEST),
    /**
     * 智能体工具不存在。
     */
    AGENT_TOOL_UNKNOWN(40004, HttpStatus.BAD_REQUEST),
    /**
     * 工作区路径不合法。
     */
    AGENT_WORKSPACE_PATH_INVALID(40005, HttpStatus.BAD_REQUEST),
    /**
     * 文件匹配模式不合法。
     */
    AGENT_TOOL_GLOB_INVALID(40006, HttpStatus.BAD_REQUEST),
    /**
     * 搜索模式不合法。
     */
    AGENT_TOOL_PATTERN_INVALID(40007, HttpStatus.BAD_REQUEST),
    /**
     * 待替换文本不能为空。
     */
    AGENT_TOOL_EDIT_EMPTY_OLD(40008, HttpStatus.BAD_REQUEST),
    /**
     * 智能体必须绑定模型。
     */
    AGENT_MODEL_REQUIRED(40009, HttpStatus.BAD_REQUEST),
    /**
     * 渠道类型不支持。
     */
    CHANNEL_TYPE_INVALID(40010, HttpStatus.BAD_REQUEST),
    /**
     * 渠道凭证不合法。
     */
    CHANNEL_CREDENTIAL_INVALID(40011, HttpStatus.BAD_REQUEST),
    /**
     * 默认模型必须属于已绑定模型集合。
     */
    AGENT_DEFAULT_MODEL_INVALID(40012, HttpStatus.BAD_REQUEST),
    /**
     * 工具组未完整选择。
     */
    AGENT_TOOL_GROUP_INCOMPLETE(40013, HttpStatus.BAD_REQUEST),
    /**
     * 工具需要沙箱但沙箱未开通。
     */
    AGENT_TOOL_SANDBOX_UNAVAILABLE(40014, HttpStatus.BAD_REQUEST),
    /**
     * 消息内容超过长度限制。
     */
    MSG_CONTENT_TOO_LONG(40015, HttpStatus.BAD_REQUEST),
    /**
     * 未登录或登录凭证无效。
     */
    NOT_LOGGED_IN(40101, HttpStatus.UNAUTHORIZED),
    /**
     * 登录已过期。
     */
    LOGIN_EXPIRED(40102, HttpStatus.UNAUTHORIZED),
    /**
     * 账号或密码错误。
     */
    LOGIN_FAILED(40103, HttpStatus.UNAUTHORIZED),
    /**
     * 账号已被禁用。
     */
    ACCOUNT_DISABLED(40104, HttpStatus.UNAUTHORIZED),
    /**
     * 登录已失效（凭证已撤销）。
     */
    TOKEN_REVOKED(40105, HttpStatus.UNAUTHORIZED),
    /**
     * 续期凭据无效（摘要不存在、已过期或已作废）。
     */
    REFRESH_TOKEN_INVALID(40106, HttpStatus.UNAUTHORIZED),
    /**
     * 账号待审核。
     */
    ACCOUNT_PENDING_REVIEW(40107, HttpStatus.UNAUTHORIZED),
    /**
     * 账号审核未通过。
     */
    ACCOUNT_REJECTED(40108, HttpStatus.UNAUTHORIZED),
    /**
     * 无权限。
     */
    NO_PERMISSION(40301, HttpStatus.FORBIDDEN),
    /**
     * 不能操作自己。
     */
    CANNOT_OPERATE_SELF(40302, HttpStatus.FORBIDDEN),
    /**
     * 请求的接口不存在（URI 未映射：已下线接口或拼错路径）。
     */
    API_NOT_FOUND(40400, HttpStatus.NOT_FOUND),
    /**
     * 用户不存在。
     */
    USER_NOT_FOUND(40401, HttpStatus.NOT_FOUND),
    /**
     * 文件不存在。
     */
    FILE_NOT_FOUND(40402, HttpStatus.NOT_FOUND),
    /**
     * 接入通道不存在。
     */
    AI_CHANNEL_NOT_FOUND(40403, HttpStatus.NOT_FOUND),
    /**
     * 模型不存在。
     */
    AI_MODEL_NOT_FOUND(40404, HttpStatus.NOT_FOUND),
    /**
     * 技能不存在（技能 ID、名称或资源路径）。
     */
    SKILL_NOT_FOUND(40405, HttpStatus.NOT_FOUND),
    /**
     * Skill version does not exist or has been cleaned up.
     */
    SKILL_VERSION_NOT_FOUND(40413, HttpStatus.NOT_FOUND),
    /**
     * 智能体不存在。
     */
    AGENT_NOT_FOUND(40406, HttpStatus.NOT_FOUND),
    /**
     * 渠道账号未绑定智能体。
     */
    AGENT_NOT_BOUND(40407, HttpStatus.NOT_FOUND),
    /**
     * 文件不存在。
     */
    AGENT_TOOL_FILE_NOT_FOUND(40408, HttpStatus.NOT_FOUND),
    /**
     * 渠道账号不存在。
     */
    CHANNEL_ACCOUNT_NOT_FOUND(40409, HttpStatus.NOT_FOUND),
    /**
     * 项目不存在。
     */
    PROJECT_NOT_FOUND(40410, HttpStatus.NOT_FOUND),
    /**
     * 会话不存在。
     */
    SESSION_NOT_FOUND(40411, HttpStatus.NOT_FOUND),
    /**
     * 项目文件不存在。
     */
    PROJECT_FILE_NOT_FOUND(40412, HttpStatus.NOT_FOUND),
    /**
     * 数据已存在（唯一约束冲突的通用兜底，不区分具体字段）。
     */
    DATA_CONFLICT(40900, HttpStatus.CONFLICT),
    /**
     * 用户名已存在。
     */
    USERNAME_EXISTS(40901, HttpStatus.CONFLICT),
    /**
     * 邮箱已存在。
     */
    EMAIL_EXISTS(40902, HttpStatus.CONFLICT),
    /**
     * 通道名称已存在。
     */
    AI_CHANNEL_NAME_EXISTS(40903, HttpStatus.CONFLICT),
    /**
     * 该通道下模型标识已存在。
     */
    AI_MODEL_KEY_EXISTS(40904, HttpStatus.CONFLICT),
    /**
     * 通道下仍有模型，不能删除。
     */
    AI_CHANNEL_NOT_EMPTY(40905, HttpStatus.CONFLICT),
    /**
     * 技能名称已存在。
     */
    SKILL_NAME_EXISTS(40906, HttpStatus.CONFLICT),
    /**
     * 智能体名称已存在。
     */
    AGENT_NAME_EXISTS(40907, HttpStatus.CONFLICT),
    /**
     * 渠道账号绑定冲突。
     */
    AGENT_BINDING_CONFLICT(40908, HttpStatus.CONFLICT),
    /**
     * 同类型下渠道账号标识已存在。
     */
    CHANNEL_ACCOUNT_KEY_EXISTS(40909, HttpStatus.CONFLICT),
    /**
     * 项目名称已存在。
     */
    PROJECT_NAME_EXISTS(40910, HttpStatus.CONFLICT),
    /**
     * 该会话正在生成回复。
     */
    SESSION_GENERATING(40911, HttpStatus.CONFLICT),
    /**
     * 原密码错误。
     */
    OLD_PASSWORD_WRONG(42201, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 默认模型不能停用或删除。
     */
    AI_DEFAULT_MODEL_PROTECTED(42202, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 通道下存在默认模型，请先切换默认模型。
     */
    AI_CHANNEL_HAS_DEFAULT_MODEL(42203, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 默认模型必须支持文本输出。
     */
    AI_MODEL_OUTPUT_TEXT_REQUIRED(42204, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 仅支持文本输出的模型可以连通性测试。
     */
    AI_MODEL_NOT_TESTABLE(42205, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 模型或所属通道未启用。
     */
    AI_MODEL_NOT_AVAILABLE(42206, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 技能包不合法（frontmatter / 文件结构 / 路径）。
     */
    SKILL_PACKAGE_INVALID(42207, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 技能包内存在多个技能，需指定 path。
     */
    SKILL_PACKAGE_AMBIGUOUS(42208, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 不支持的技能来源。
     */
    SKILL_SOURCE_UNSUPPORTED(42209, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 技能来源不允许访问（主机不在允许列表或指向内网地址）。
     */
    SKILL_SOURCE_FORBIDDEN(42210, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 技能未启用。
     */
    SKILL_NOT_AVAILABLE(42211, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 该技能来源不支持重新同步。
     */
    SKILL_SOURCE_NOT_SYNCABLE(42212, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 同步内容与当前技能名不一致。
     */
    SKILL_RESYNC_NAME_MISMATCH(42213, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 智能体未启用。
     */
    AGENT_NOT_AVAILABLE(42214, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 渠道不可用（停用、当前身份无权使用或运行期不可用）。
     */
    CHANNEL_ACCOUNT_NOT_AVAILABLE(42215, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 智能体绑定的模型不可用。
     */
    AGENT_MODEL_UNAVAILABLE(42216, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 智能体挂载的技能不可用。
     */
    AGENT_SKILL_NOT_AVAILABLE(42217, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 智能体挂载的技能全部不可用。
     */
    AGENT_SKILL_ALL_UNAVAILABLE(42218, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 被渠道账号绑定的智能体不能停用或删除。
     */
    AGENT_CHANNEL_BOUND_PROTECTED(42219, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 模型已被智能体使用，不能停用或删除。
     */
    AI_MODEL_IN_USE_BY_AGENT(42220, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 技能已被智能体挂载，不能停用或删除。
     */
    SKILL_IN_USE_BY_AGENT(42221, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 文件超过大小限制。
     */
    AGENT_TOOL_FILE_TOO_LARGE(42222, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 不支持二进制文件。
     */
    AGENT_TOOL_BINARY_UNSUPPORTED(42223, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 未找到待替换文本。
     */
    AGENT_TOOL_EDIT_NO_MATCH(42224, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 待替换文本出现多次。
     */
    AGENT_TOOL_EDIT_MULTIPLE_MATCH(42225, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 正则扫描超时。
     */
    AGENT_TOOL_REGEX_TIMEOUT(42226, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 渠道账号已被智能体绑定。
     */
    CHANNEL_ACCOUNT_BOUND(42227, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 平台内置账号只读。
     */
    CHANNEL_ACCOUNT_BUILT_IN_PROTECTED(42228, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 暂存批次不存在或已清理。
     */
    SKILL_BATCH_NOT_FOUND(42229, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 暂存批次已过期。
     */
    SKILL_BATCH_EXPIRED(42230, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 暂存批次状态不允许该操作。
     */
    SKILL_BATCH_STATE_INVALID(42231, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 提交项不合法（不属于本次准备结果或超过提交上限）。
     */
    SKILL_BATCH_PATH_INVALID(42232, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 已有未完成的准备批次。
     */
    SKILL_BATCH_ALREADY_ACTIVE(42233, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 历史会话只读，不能继续对话。
     */
    SESSION_NOT_ACTIVE(42234, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 项目初始内容导入中。
     */
    PROJECT_IMPORTING(42235, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 项目初始内容导入失败。
     */
    PROJECT_INIT_FAILED(42236, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 项目数量已达上限。
     */
    PROJECT_QUOTA_EXCEEDED(42237, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 会话数量已达上限。
     */
    SESSION_QUOTA_EXCEEDED(42238, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 项目文件总大小超过上限。
     */
    PROJECT_DATA_TOO_LARGE(42239, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 导入内容不合法。
     */
    PROJECT_IMPORT_INVALID(42240, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 导入来源不允许访问。
     */
    PROJECT_IMPORT_SOURCE_FORBIDDEN(42241, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 工具调用轮数超过上限。
     */
    AI_CHAT_TOOL_LIMIT(42242, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 文件超过预览大小上限。
     */
    PROJECT_FILE_TOO_LARGE(42243, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 文件不支持预览。
     */
    PROJECT_FILE_UNSUPPORTED(42244, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 当前状态不允许该操作。
     */
    PROJECT_IMPORT_STATE_INVALID(42245, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * Skill version state does not allow the requested operation.
     */
    SKILL_VERSION_STATE_INVALID(42246, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 当前账号状态不允许该操作。
     */
    USER_STATUS_TRANSITION_INVALID(42247, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 工具执行超时。
     */
    AGENT_TOOL_TIMEOUT(42248, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 上下文百分比压缩要求默认模型已配置有效最大上下文。
     */
    AGENT_COMPACTION_CONTEXT_REQUIRED(42249, HttpStatus.UNPROCESSABLE_CONTENT),
    /**
     * 登录尝试过于频繁。
     */
    LOGIN_TOO_MANY_ATTEMPTS(42901, HttpStatus.TOO_MANY_REQUESTS),
    /**
     * 系统繁忙，请稍后重试。
     */
    SYSTEM_BUSY(50000, HttpStatus.INTERNAL_SERVER_ERROR),
    /**
     * 技能文件存储异常。
     */
    SKILL_STORAGE_ERROR(50001, HttpStatus.INTERNAL_SERVER_ERROR),
    /**
     * 技能暂存写入失败。
     */
    SKILL_STAGING_ERROR(50002, HttpStatus.INTERNAL_SERVER_ERROR),
    /**
     * 渠道凭证加解密失败。
     */
    CHANNEL_CREDENTIAL_CIPHER_ERROR(50003, HttpStatus.INTERNAL_SERVER_ERROR),
    /**
     * 工作区操作失败。
     */
    AGENT_WORKSPACE_ERROR(50004, HttpStatus.INTERNAL_SERVER_ERROR),
    /**
     * 技能导入失败（上游错误、网络或 TLS 失败）。
     */
    SKILL_IMPORT_FAILED(50201, HttpStatus.BAD_GATEWAY),
    /**
     * 初始内容导入失败。
     */
    PROJECT_IMPORT_FAILED(50202, HttpStatus.BAD_GATEWAY),
    /**
     * 对话生成失败。
     */
    AI_CHAT_FAILED(50203, HttpStatus.BAD_GATEWAY),
    /**
     * 技能导入超时。
     */
    SKILL_IMPORT_TIMEOUT(50401, HttpStatus.GATEWAY_TIMEOUT),
    /**
     * 初始内容导入超时。
     */
    PROJECT_IMPORT_TIMEOUT(50402, HttpStatus.GATEWAY_TIMEOUT);

    private final int code;
    private final HttpStatus httpStatus;

    ErrorCode(int code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    /**
     * 按数字码解析错误码。
     *
     * @param code 数字码
     * @return 对应错误码；未登记返回 null
     */
    public static ErrorCode ofCode(int code) {
        for (ErrorCode value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return null;
    }
}

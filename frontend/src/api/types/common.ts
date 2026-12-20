/**
 * 通用出入参类型与跨领域枚举：与具体业务模块无关、被多个模块共用的结构。
 */

/** 统一响应结构（code 为 0 时 data 即业务数据） */
export interface ApiResponse<T> {
  code: number
  msg: string
  data: T
}

/**
 * 启用状态，对齐后端 common.enums.EnabledStatus：1-启用 / 0-停用。
 *
 * 账号、接入通道、模型与技能共用的同一组库值；业务代码用这里的常量比较，
 * 不写 0 / 1 字面量。
 */
export const EnabledStatus = {
  Enabled: 1,
  Disabled: 0,
} as const

export type EnabledStatus = (typeof EnabledStatus)[keyof typeof EnabledStatus]

/**
 * 扩展参数：JSON 对象，值允许字符串/数字/布尔/对象/数组。
 *
 * 模型配置与渠道管理共用同一形状；具体哪些键不能用由各领域的保留键约束。
 */
export type ExtParams = Record<string, unknown>

/**
 * 业务响应码，对齐后端 common.ErrorCode：0-成功，其余为各模块错误码。
 *
 * 这里只登记前端需要分支处理的码；未登记的码按接口返回文案直接展示。
 */
export const ErrorCode = {
  Success: 0,
  /** 未登录或登录凭证无效 */
  NotLoggedIn: 40101,
  /** 登录已过期 */
  LoginExpired: 40102,
  /** 登录已失效（凭证已撤销） */
  TokenRevoked: 40105,
  /** 续期凭据无效 */
  RefreshTokenInvalid: 40106,
  /** 用户名已存在 */
  UsernameExists: 40901,
  /** 邮箱已存在 */
  EmailExists: 40902,
  /** 通道名称已存在 */
  ChannelNameExists: 40903,
  /** 该通道下模型标识已存在 */
  ModelKeyExists: 40904,
  /** 技能名称已存在 */
  SkillNameExists: 40906,
  /** 同类型下渠道账号标识已存在 */
  ChannelAccountKeyExists: 40909,
  /** 原密码错误 */
  OldPasswordWrong: 42201,
  /** 文件大小超过限制 */
  FileTooLarge: 40003,
  /** 消息内容超过长度限制 */
  MessageContentTooLong: 40015,
  /** 当前渠道账号未绑定智能体 */
  ChannelNotBound: 40407,
  /** 渠道账号不存在 */
  ChannelAccountNotFound: 40409,
  /** 项目不存在 */
  ProjectNotFound: 40410,
  /** 会话不存在 */
  SessionNotFound: 40411,
  /** 项目文件不存在 */
  ProjectFileNotFound: 40412,
  /** 项目名称已存在 */
  ProjectNameExists: 40910,
  /** 该会话正在生成回复 */
  SessionGenerating: 40911,
  /** 模型或所属通道未启用 */
  ModelOrChannelDisabled: 42206,
  /** 智能体已停用或不可用 */
  AgentDisabled: 42214,
  /** 渠道账号不可用 */
  ChannelAccountUnavailable: 42215,
  /** 智能体模型不可用 */
  AgentModelUnavailable: 42216,
  /** 智能体挂载的技能全部不可用 */
  AgentSkillAllUnavailable: 42218,
  /** 历史会话只读，不能继续对话 */
  HistorySessionReadonly: 42234,
  /** 项目初始内容导入中 */
  ProjectImporting: 42235,
  /** 项目初始内容导入失败 */
  ProjectInitFailed: 42236,
  /** 项目数量已达上限 */
  ProjectLimitReached: 42237,
  /** 会话数量已达上限 */
  SessionLimitReached: 42238,
  /** 项目文件总大小超过上限 */
  ProjectFileSizeExceeded: 42239,
  /** 导入内容不合法 */
  ImportInvalid: 42240,
  /** 导入来源不允许访问 */
  ImportSourceForbidden: 42241,
  /** 工具调用轮数超过上限 */
  ToolRoundLimit: 42242,
  /** 文件超过预览大小上限 */
  FilePreviewTooLarge: 42243,
  /** 文件不支持预览 */
  FilePreviewUnsupported: 42244,
  /** 当前状态不允许该操作 */
  StateNotAllowed: 42245,
  /** 初始内容导入失败 */
  ImportFailed: 50202,
  /** 对话生成失败 */
  ChatFailed: 50203,
  /** 初始内容导入超时 */
  ImportTimeout: 50402,
} as const

export type ErrorCode = (typeof ErrorCode)[keyof typeof ErrorCode]

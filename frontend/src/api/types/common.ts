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
} as const

export type ErrorCode = (typeof ErrorCode)[keyof typeof ErrorCode]

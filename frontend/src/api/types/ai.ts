/**
 * 模型配置管理出入参类型，字段严格对应 docs/hld/模型配置管理-后端/05-API文档.md。
 */

import type { EnabledStatus, ExtParams } from '@/api/types/common'

/** 内容模态，对齐后端 ai.modelconfig.api.enums.Modality */
export const Modality = {
  Text: 'TEXT',
  Image: 'IMAGE',
  Audio: 'AUDIO',
  Video: 'VIDEO',
} as const

export type Modality = (typeof Modality)[keyof typeof Modality]

/** 接入协议，对齐后端 ai.modelconfig.api.enums.ModelProtocol：本期仅支持 OpenAI 兼容 */
export const ModelProtocol = {
  OpenAiCompatible: 'OPENAI_COMPATIBLE',
} as const

export type ModelProtocol = (typeof ModelProtocol)[keyof typeof ModelProtocol]

/** 扩展参数：JSON 对象，值允许字符串/数字/布尔/对象/数组 */
export type { ExtParams }

/** 接入通道（API 文档 2.1） */
export interface AiChannel {
  id: number
  brand: string
  name: string
  protocol: ModelProtocol
  baseUrl: string
  /** 脱敏密钥，如 `****3f9a`；未配置为空串 */
  apiKeyMasked: string
  apiKeyConfigured: boolean
  extParams: ExtParams
  status: EnabledStatus
  sort: number
  /** 通道下未删除模型数量 */
  modelCount: number
  createTime: string
  updateTime: string
}

/** 新增通道入参（API 文档 2.2） */
export interface ChannelCreatePayload {
  brand: string
  name: string
  protocol: ModelProtocol
  baseUrl: string
  apiKey: string
  extParams: ExtParams
  sort: number
}

/** 编辑通道入参（API 文档 2.3）：apiKey 省略表示保持原密钥不变 */
export interface ChannelUpdatePayload {
  brand: string
  name: string
  protocol: ModelProtocol
  baseUrl: string
  apiKey?: string
  /** 省略表示不修改，`{}` 表示清空，对象表示整体替换 */
  extParams: ExtParams
  sort: number
}

/** 模型（API 文档 2.6） */
export interface AiModel {
  id: number
  channelId: number
  channelName: string
  modelKey: string
  displayName: string
  inputModalities: Modality[]
  outputModalities: Modality[]
  /** 温度，0.00–2.00 */
  temperature: number
  /** 最大输出长度，0 表示模型默认上限 */
  maxTokens: number
  /** 模型最大上下文 token 数，默认 262144 */
  contextWindowTokens: number
  extParams: ExtParams
  isDefault: boolean
  status: EnabledStatus
  sort: number
  createTime: string
  updateTime: string
}

/** 模型分页查询参数（API 文档 2.6） */
export interface ModelPageQuery {
  page: number
  size: number
  /** 省略表示全部通道 */
  channelId?: number
  /** 模型标识或展示名前缀 */
  keyword?: string
  status?: EnabledStatus
  /** 输出模态筛选 */
  outputModality?: Modality
}

/** 模型分页返回（API 文档 2.6） */
export interface ModelPageResult {
  total: number
  page: number
  size: number
  list: AiModel[]
}

/** 新增模型入参（API 文档 2.7） */
export interface ModelCreatePayload {
  channelId: number
  modelKey: string
  displayName: string
  inputModalities: Modality[]
  outputModalities: Modality[]
  temperature: number
  maxTokens: number
  contextWindowTokens: number
  extParams: ExtParams
  sort: number
}

/** 编辑模型入参（API 文档 2.8）：所属通道不可变更 */
export interface ModelUpdatePayload {
  modelKey: string
  displayName: string
  inputModalities: Modality[]
  outputModalities: Modality[]
  temperature: number
  maxTokens: number
  contextWindowTokens?: number
  /** 省略表示不修改，`{}` 表示清空，对象表示整体替换 */
  extParams: ExtParams
  sort: number
}

/** 连通性测试结果分类，对齐后端 ai.modelconfig.api.enums.ConnectivityCategory */
export const ConnectivityCategory = {
  Success: 'SUCCESS',
  AuthFailed: 'AUTH_FAILED',
  ModelNotFound: 'MODEL_NOT_FOUND',
  Timeout: 'TIMEOUT',
  Network: 'NETWORK',
  ServerError: 'SERVER_ERROR',
  Unknown: 'UNKNOWN',
} as const

export type ConnectivityCategory = (typeof ConnectivityCategory)[keyof typeof ConnectivityCategory]

/** 连通性测试结果（API 文档 2.12），不落库 */
export interface ModelTestResult {
  success: boolean
  category: ConnectivityCategory
  latencyMs: number
  /** 脱敏后的技术摘要，≤200 字符 */
  detail: string
}

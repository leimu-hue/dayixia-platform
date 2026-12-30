/**
 * 智能体管理出入参类型，字段严格对应 docs/hld/智能体管理-后端/05-API文档.md。
 */

import type { EnabledStatus } from '@/api/types/common'

/** 智能体摘要（API 文档 2.1） */
export interface AgentSummary {
  id: number
  name: string
  description: string
  /** 图标 key 或 emoji */
  icon: string
  status: EnabledStatus
  sort: number
  modelId: number
  /** 默认模型展示名；模型已删除时为「已删除」 */
  modelName: string
  /** 默认模型所属通道名称，用于区分不同提供商的同名模型 */
  modelChannelName: string
  modelCount: number
  skillCount: number
  toolCount: number
  /** 是否被任一渠道账号绑定 */
  bound: boolean
  updateTime: string
}

/** 智能体分页查询参数（API 文档 2.1） */
export interface AgentPageQuery {
  page: number
  size: number
  /** 名称或描述关键字，最长 64 */
  keyword?: string
  status?: EnabledStatus
}

/** 智能体分页返回（API 文档 2.1） */
export interface AgentPageResult {
  total: number
  page: number
  size: number
  list: AgentSummary[]
}

/** 已绑定模型（API 文档 2.2） */
export interface AgentModel {
  modelId: number
  modelName: string
  /** 所属通道名称，用于区分不同提供商的同名模型 */
  channelName: string
  isDefault: boolean
  status: EnabledStatus
}

/** 表单里使用的模型引用：只保留选择与展示需要的字段 */
export interface AgentModelRef {
  modelId: number
  modelName: string
  channelName: string
}

/** 挂载技能（API 文档 2.2） */
export interface AgentSkill {
  id: number
  name: string
}

/** 上下文压缩触发方式 */
export const CompactionTriggerType = {
  ContextPercent: 'CONTEXT_PERCENT',
  TokenCount: 'TOKEN_COUNT',
} as const

export type CompactionTriggerType =
  (typeof CompactionTriggerType)[keyof typeof CompactionTriggerType]

/** 上下文压缩方式 */
export const CompactionMode = {
  Window: 'WINDOW',
  ModelSummary: 'MODEL_SUMMARY',
} as const

export type CompactionMode = (typeof CompactionMode)[keyof typeof CompactionMode]

/** 智能体上下文压缩配置 */
export interface AgentCompactionConfig {
  triggerType: CompactionTriggerType | null
  triggerValue: number
  compactionMode: CompactionMode
  windowSize: number
  compactionPrompt: string
}

/** 保存智能体压缩配置入参 */
export type AgentCompactionPayload = AgentCompactionConfig

/** 智能体详情（API 文档 2.2） */
export interface AgentDetail extends AgentSummary {
  systemPrompt: string
  models: AgentModel[]
  welcomeMessage: string
  suggestedQuestions: string[]
  skills: AgentSkill[]
  toolKeys: string[]
  createTime: string
  compactionConfig: AgentCompactionConfig
}

/** 新建智能体入参（API 文档 2.3） */
export interface AgentCreatePayload {
  name: string
  description?: string
  icon?: string
  systemPrompt: string
  modelIds: number[]
  defaultModelId: number
  skillIds?: number[]
  toolKeys?: string[]
  welcomeMessage?: string
  suggestedQuestions?: string[]
  sort?: number
}

/** 保存基本信息入参（API 文档 2.4） */
export interface AgentBasicPayload {
  name: string
  description?: string
  icon?: string
  sort?: number
}

/** 保存提示词入参（API 文档 2.5） */
export interface AgentPromptPayload {
  systemPrompt: string
  welcomeMessage?: string
  suggestedQuestions?: string[]
}

/** 保存模型入参（API 文档 2.6） */
export interface AgentModelsPayload {
  modelIds: number[]
  defaultModelId: number
}

/** 保存能力挂载入参（API 文档 2.7） */
export interface AgentCapabilitiesPayload {
  skillIds?: number[]
  toolKeys?: string[]
}

/** 工具目录条目（API 文档 2.10） */
export interface AgentTool {
  name: string
  description: string
  requiresSandbox: boolean
}

/** 工具目录分组（API 文档 2.10） */
export interface AgentToolGroup {
  group: string
  description: string
  requiresSandbox: boolean
  tools: AgentTool[]
}

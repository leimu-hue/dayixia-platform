/**
 * 智能体摘要类型，字段严格对应 docs/hld/智能体管理-后端/05-API文档.md。
 *
 * 渠道管理只消费绑定下拉需要的摘要；完整智能体页面另行实现。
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

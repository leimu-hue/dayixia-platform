import { request } from '@/api/client'
import type { AgentPageQuery, AgentPageResult } from '@/api/types/agent'

/**
 * 分页查询智能体（2.1）。
 *
 * 渠道管理的绑定下拉复用该接口：只取启用中的前 100 条，按名称在本地搜索。
 */
export function fetchAgents(params: AgentPageQuery): Promise<AgentPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.keyword) query.set('keyword', params.keyword)
  if (params.status !== undefined) query.set('status', String(params.status))
  return request<AgentPageResult>(`/admin/ai/agents?${query.toString()}`)
}

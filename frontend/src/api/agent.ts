import { request } from '@/api/client'
import type {
  AgentBasicPayload,
  AgentCapabilitiesPayload,
  AgentCompactionPayload,
  AgentCreatePayload,
  AgentDetail,
  AgentModelsPayload,
  AgentPageQuery,
  AgentPageResult,
  AgentPromptPayload,
  AgentToolGroup,
} from '@/api/types/agent'
import type { EnabledStatus } from '@/api/types/common'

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

/** 查询智能体详情（2.2）：含挂载关系与渠道绑定标记 */
export function fetchAgent(id: number): Promise<AgentDetail> {
  return request<AgentDetail>(`/admin/ai/agents/${id}`)
}

/** 新建智能体（2.3）：一次提交基本信息与挂载关系 */
export function createAgent(payload: AgentCreatePayload): Promise<AgentDetail> {
  return request<AgentDetail>('/admin/ai/agents', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 保存基本信息（2.4）：只更新名称、描述、图标与排序 */
export function updateAgentBasic(id: number, payload: AgentBasicPayload): Promise<AgentDetail> {
  return request<AgentDetail>(`/admin/ai/agents/${id}/basic`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 保存提示词（2.5）：只更新系统提示词、欢迎语与推荐问题 */
export function updateAgentPrompt(id: number, payload: AgentPromptPayload): Promise<AgentDetail> {
  return request<AgentDetail>(`/admin/ai/agents/${id}/prompt`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 保存模型集合与默认模型（2.6）：整体替换 */
export function updateAgentModels(id: number, payload: AgentModelsPayload): Promise<AgentDetail> {
  return request<AgentDetail>(`/admin/ai/agents/${id}/models`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 保存智能体上下文压缩配置：整体保存触发方式、压缩方式、窗口条数与提示词 */
export function updateAgentCompaction(
  id: number,
  payload: AgentCompactionPayload,
): Promise<AgentDetail> {
  return request<AgentDetail>(`/admin/ai/agents/${id}/compaction`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 保存能力挂载（2.7）：整体替换技能与工具 */
export function updateAgentCapabilities(
  id: number,
  payload: AgentCapabilitiesPayload,
): Promise<AgentDetail> {
  return request<AgentDetail>(`/admin/ai/agents/${id}/capabilities`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 启用 / 停用智能体（2.8）：被渠道绑定时禁止停用 */
export function updateAgentStatus(id: number, status: EnabledStatus): Promise<null> {
  return request<null>(`/admin/ai/agents/${id}/status`, {
    method: 'PUT',
    body: JSON.stringify({ status }),
  })
}

/** 逻辑删除智能体（2.9）：被渠道绑定时禁止删除 */
export function deleteAgent(id: number): Promise<null> {
  return request<null>(`/admin/ai/agents/${id}`, { method: 'DELETE' })
}

/** 查询平台内置工具目录（2.10）：按组返回，同组工具必须整组选择 */
export function fetchToolCatalog(): Promise<AgentToolGroup[]> {
  return request<AgentToolGroup[]>('/admin/ai/tools')
}

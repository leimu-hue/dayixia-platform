import { request } from '@/api/client'
import type {
  AiChannel,
  AiModel,
  ChannelCreatePayload,
  ChannelUpdatePayload,
  ModelCreatePayload,
  ModelPageQuery,
  ModelPageResult,
  ModelTestResult,
  ModelUpdatePayload,
} from '@/api/types/ai'
import type { EnabledStatus } from '@/api/types/common'

/** 查询全部接入通道（2.1）：含模型数与脱敏密钥 */
export function fetchChannels(): Promise<AiChannel[]> {
  return request<AiChannel[]>('/admin/ai/channels')
}

/** 新增接入通道（2.2）：密钥必填 */
export function createChannel(payload: ChannelCreatePayload): Promise<AiChannel> {
  return request<AiChannel>('/admin/ai/channels', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 编辑接入通道（2.3）：apiKey 省略表示不修改 */
export function updateChannel(id: number, payload: ChannelUpdatePayload): Promise<AiChannel> {
  return request<AiChannel>(`/admin/ai/channels/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 启用 / 停用通道（2.4）：通道下存在默认模型时不允许停用 */
export function updateChannelStatus(id: number, status: EnabledStatus): Promise<null> {
  return request<null>(`/admin/ai/channels/${id}/status`, {
    method: 'PUT',
    body: JSON.stringify({ status }),
  })
}

/** 分页查询模型（2.6） */
export function fetchModels(params: ModelPageQuery): Promise<ModelPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.channelId !== undefined) query.set('channelId', String(params.channelId))
  if (params.keyword) query.set('keyword', params.keyword)
  if (params.status !== undefined) query.set('status', String(params.status))
  if (params.outputModality) query.set('outputModality', params.outputModality)
  return request<ModelPageResult>(`/admin/ai/models?${query.toString()}`)
}

/**
 * 按模型 ID 从模型配置中读取完整模型信息（只读模型侧配置，不在智能体处重复存储）。
 * 模型列表接口按页返回，按页定位，避免默认模型不在第一页时误判为未配置。
 */
export async function findModelById(modelId: number): Promise<AiModel | null> {
  const size = 100
  let page = 1
  while (true) {
    const result = await fetchModels({ page, size })
    const matched = result.list.find((model) => model.id === modelId)
    if (matched) return matched
    if (result.list.length === 0 || page * size >= result.total) return null
    page += 1
  }
}

/** 在指定通道下新增模型（2.7） */
export function createModel(payload: ModelCreatePayload): Promise<AiModel> {
  return request<AiModel>('/admin/ai/models', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 编辑模型（2.8）：所属通道不可变更 */
export function updateModel(id: number, payload: ModelUpdatePayload): Promise<AiModel> {
  return request<AiModel>(`/admin/ai/models/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 启用 / 停用模型（2.9）：默认模型不允许停用 */
export function updateModelStatus(id: number, status: EnabledStatus): Promise<null> {
  return request<null>(`/admin/ai/models/${id}/status`, {
    method: 'PUT',
    body: JSON.stringify({ status }),
  })
}

/** 设为平台默认模型（2.10） */
export function setDefaultModel(id: number): Promise<null> {
  return request<null>(`/admin/ai/models/${id}/default`, { method: 'PUT' })
}

/** 删除模型（2.11）：默认模型不允许删除 */
export function deleteModel(id: number): Promise<null> {
  return request<null>(`/admin/ai/models/${id}`, { method: 'DELETE' })
}

/** 连通性测试（2.12）：结果不落库 */
export function testModel(id: number): Promise<ModelTestResult> {
  return request<ModelTestResult>(`/admin/ai/models/${id}/test`, { method: 'POST' })
}

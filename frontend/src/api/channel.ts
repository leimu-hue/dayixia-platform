import { request } from '@/api/client'
import type {
  ChannelAccount,
  ChannelAccountBindingPayload,
  ChannelAccountCreatePayload,
  ChannelAccountPageQuery,
  ChannelAccountPageResult,
  ChannelAccountUpdatePayload,
  ChannelTypeDescriptor,
} from '@/api/types/channel'
import type { EnabledStatus } from '@/api/types/common'

/** 查询渠道类型目录（2.1）：返回支持的类型、账号标识规则与凭证字段 */
export function fetchChannelTypes(): Promise<ChannelTypeDescriptor[]> {
  return request<ChannelTypeDescriptor[]>('/admin/ai/channel-types')
}

/** 分页查询渠道账号（2.2）：支持类型 / 状态 / 关键字筛选 */
export function fetchChannelAccounts(
  params: ChannelAccountPageQuery,
): Promise<ChannelAccountPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.channelType) query.set('channelType', params.channelType)
  if (params.status !== undefined) query.set('status', String(params.status))
  if (params.keyword) query.set('keyword', params.keyword)
  return request<ChannelAccountPageResult>(`/admin/ai/channel-accounts?${query.toString()}`)
}

/** 查询渠道账号详情（2.3） */
export function fetchChannelAccount(id: number): Promise<ChannelAccount> {
  return request<ChannelAccount>(`/admin/ai/channel-accounts/${id}`)
}

/** 新建渠道账号（2.4）：账号标识创建后不可修改 */
export function createChannelAccount(
  payload: ChannelAccountCreatePayload,
): Promise<ChannelAccount> {
  return request<ChannelAccount>('/admin/ai/channel-accounts', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 编辑渠道账号（2.5）：credential 省略表示保持原凭证 */
export function updateChannelAccount(
  id: number,
  payload: ChannelAccountUpdatePayload,
): Promise<ChannelAccount> {
  return request<ChannelAccount>(`/admin/ai/channel-accounts/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 启用 / 停用渠道账号（2.6）：停用保留绑定 */
export function updateChannelAccountStatus(id: number, status: EnabledStatus): Promise<null> {
  return request<null>(`/admin/ai/channel-accounts/${id}/status`, {
    method: 'PUT',
    body: JSON.stringify({ status }),
  })
}

/** 逻辑删除渠道账号（2.7）：被智能体绑定时服务端拒绝 */
export function deleteChannelAccount(id: number): Promise<null> {
  return request<null>(`/admin/ai/channel-accounts/${id}`, { method: 'DELETE' })
}

/** 绑定 / 改绑 / 解绑智能体（2.8） */
export function setChannelAccountAgentBinding(
  id: number,
  payload: ChannelAccountBindingPayload,
): Promise<null> {
  return request<null>(`/admin/ai/channel-accounts/${id}/agent-binding`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

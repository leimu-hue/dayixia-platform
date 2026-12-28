import { request } from '@/api/client'
import type { UserPageQuery, UserPageResult } from '@/api/types/admin'
import type { EnabledStatus } from '@/api/types/common'

/** 管理端用户列表查询（2.10） */
export function fetchUsers(params: UserPageQuery): Promise<UserPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.id !== undefined) query.set('id', String(params.id))
  if (params.keyword) query.set('keyword', params.keyword)
  if (params.status !== undefined) query.set('status', String(params.status))
  return request<UserPageResult>(`/admin/users?${query.toString()}`)
}

/** 管理端启用 / 禁用账号（2.11） */
export function updateUserStatus(id: number, status: EnabledStatus): Promise<null> {
  return request<null>(`/admin/users/${id}/status`, {
    method: 'PUT',
    body: JSON.stringify({ status }),
  })
}

/** 管理端审核通过账号（2.12） */
export function approveUser(id: number): Promise<null> {
  return request<null>(`/admin/users/${id}/approve`, { method: 'POST' })
}

/** 管理端审核驳回账号（2.13） */
export function rejectUser(id: number, reason: string): Promise<null> {
  return request<null>(`/admin/users/${id}/reject`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  })
}

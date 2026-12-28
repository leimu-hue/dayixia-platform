import { request } from '@/api/client'
import type { MessagePageResult } from '@/api/types/message'

/** 分页查询当前用户平台消息（2.14） */
export function fetchMessages(params: { page: number; size: number }): Promise<MessagePageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  return request<MessagePageResult>(`/messages?${query.toString()}`)
}

/** 查询当前用户未读平台消息数（2.15） */
export function fetchUnreadMessageCount(): Promise<number> {
  return request<number>('/messages/unread-count')
}

/** 标记当前用户单条平台消息已读（2.16） */
export function markMessageRead(id: number): Promise<null> {
  return request<null>(`/messages/${id}/read`, { method: 'POST' })
}

/** 标记当前用户全部平台消息已读（2.17） */
export function markAllMessagesRead(): Promise<null> {
  return request<null>('/messages/read-all', { method: 'POST' })
}

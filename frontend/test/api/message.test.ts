import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  request: vi.fn(async () => null),
}))

import { request } from '@/api/client'
import {
  fetchMessages,
  fetchUnreadMessageCount,
  markAllMessagesRead,
  markMessageRead,
} from '@/api/message'

describe('平台消息接口', () => {
  it('分页查询把页码与页大小拼进查询串', async () => {
    vi.mocked(request).mockClear()

    await fetchMessages({ page: 2, size: 10 })

    expect(request).toHaveBeenCalledWith('/messages?page=2&size=10')
  })

  it('查询未读数走 unread-count', async () => {
    vi.mocked(request).mockClear()

    await fetchUnreadMessageCount()

    expect(request).toHaveBeenCalledWith('/messages/unread-count')
  })

  it('单条已读使用 POST 子路径', async () => {
    vi.mocked(request).mockClear()

    await markMessageRead(11)

    expect(request).toHaveBeenCalledWith('/messages/11/read', { method: 'POST' })
  })

  it('全部已读使用 POST read-all', async () => {
    vi.mocked(request).mockClear()

    await markAllMessagesRead()

    expect(request).toHaveBeenCalledWith('/messages/read-all', { method: 'POST' })
  })
})

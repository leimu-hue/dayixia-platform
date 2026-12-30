import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  request: vi.fn(),
}))

import { request } from '@/api/client'
import { findModelById } from '@/api/ai'
import type { AiModel } from '@/api/types/ai'

function model(id: number): AiModel {
  return {
    id,
    channelId: 1,
    channelName: '默认通道',
    modelKey: `model-${id}`,
    displayName: `模型 ${id}`,
    inputModalities: ['TEXT'],
    outputModalities: ['TEXT'],
    temperature: 1,
    maxTokens: 0,
    contextWindowTokens: 262144,
    extParams: {},
    isDefault: false,
    status: 1,
    sort: 0,
    createTime: '',
    updateTime: '',
  }
}

describe('findModelById', () => {
  beforeEach(() => {
    vi.mocked(request).mockReset()
  })

  it('跨页查找默认模型并返回模型侧上下文配置', async () => {
    vi.mocked(request)
      .mockResolvedValueOnce({ total: 101, page: 1, size: 100, list: [model(1)] })
      .mockResolvedValueOnce({ total: 101, page: 2, size: 100, list: [model(200)] })

    const found = await findModelById(200)

    expect(found?.contextWindowTokens).toBe(262144)
    expect(request).toHaveBeenNthCalledWith(1, '/admin/ai/models?page=1&size=100')
    expect(request).toHaveBeenNthCalledWith(2, '/admin/ai/models?page=2&size=100')
  })

  it('遍历完所有页仍未找到时返回 null', async () => {
    vi.mocked(request).mockResolvedValueOnce({ total: 1, page: 1, size: 100, list: [model(1)] })

    expect(await findModelById(999)).toBeNull()
    expect(request).toHaveBeenCalledTimes(1)
  })
})

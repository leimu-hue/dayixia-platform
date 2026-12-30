import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  request: vi.fn(async () => null),
}))

import { request } from '@/api/client'
import {
  createAgent,
  deleteAgent,
  fetchAgent,
  fetchAgents,
  fetchToolCatalog,
  updateAgentCapabilities,
  updateAgentCompaction,
  updateAgentModels,
  updateAgentStatus,
} from '@/api/agent'
import { EnabledStatus } from '@/api/types/common'

describe('fetchAgents', () => {
  it('把筛选条件拼进查询串', async () => {
    vi.mocked(request).mockClear()

    await fetchAgents({ page: 2, size: 12, keyword: '代码', status: EnabledStatus.Enabled })

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/agents?page=2&size=12&keyword=%E4%BB%A3%E7%A0%81&status=1',
    )
  })

  it('省略可选筛选时不写空参数', async () => {
    vi.mocked(request).mockClear()

    await fetchAgents({ page: 1, size: 10 })

    expect(request).toHaveBeenCalledWith('/admin/ai/agents?page=1&size=10')
  })
})

describe('agent detail and lifecycle', () => {
  it('详情走 ID 路径', async () => {
    vi.mocked(request).mockClear()

    await fetchAgent(7)

    expect(request).toHaveBeenCalledWith('/admin/ai/agents/7')
  })

  it('新建以 JSON 提交完整聚合', async () => {
    vi.mocked(request).mockClear()
    const payload = {
      name: '代码助手',
      systemPrompt: 'prompt',
      modelIds: [3],
      defaultModelId: 3,
      skillIds: [2],
      toolKeys: ['read_file'],
    }

    await createAgent(payload)

    expect(request).toHaveBeenCalledWith('/admin/ai/agents', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  })

  it('模型段整体提交集合与默认模型', async () => {
    vi.mocked(request).mockClear()

    await updateAgentModels(7, { modelIds: [3, 2], defaultModelId: 3 })

    expect(request).toHaveBeenCalledWith('/admin/ai/agents/7/models', {
      method: 'PUT',
      body: JSON.stringify({ modelIds: [3, 2], defaultModelId: 3 }),
    })
  })

  it('压缩配置整体提交触发方式与摘要配置', async () => {
    vi.mocked(request).mockClear()
    const payload = {
      triggerType: 'MODEL_SUMMARY' as const,
      triggerValue: 80,
      compactionMode: 'MODEL_SUMMARY' as const,
      windowSize: 40,
      compactionPrompt: '请总结对话',
    }

    await updateAgentCompaction(7, { ...payload, triggerType: 'CONTEXT_PERCENT' as const })

    expect(request).toHaveBeenCalledWith('/admin/ai/agents/7/compaction', {
      method: 'PUT',
      body: JSON.stringify({ ...payload, triggerType: 'CONTEXT_PERCENT' }),
    })
  })

  it('能力段整体提交技能与工具', async () => {
    vi.mocked(request).mockClear()

    await updateAgentCapabilities(7, { skillIds: [], toolKeys: ['skill', 'skill_resource'] })

    expect(request).toHaveBeenCalledWith('/admin/ai/agents/7/capabilities', {
      method: 'PUT',
      body: JSON.stringify({ skillIds: [], toolKeys: ['skill', 'skill_resource'] }),
    })
  })

  it('状态与删除走独立子路径', async () => {
    vi.mocked(request).mockClear()

    await updateAgentStatus(7, EnabledStatus.Disabled)
    await deleteAgent(7)

    expect(request).toHaveBeenNthCalledWith(1, '/admin/ai/agents/7/status', {
      method: 'PUT',
      body: JSON.stringify({ status: EnabledStatus.Disabled }),
    })
    expect(request).toHaveBeenNthCalledWith(2, '/admin/ai/agents/7', { method: 'DELETE' })
  })
})

describe('fetchToolCatalog', () => {
  it('工具目录不携带查询参数', async () => {
    vi.mocked(request).mockClear()

    await fetchToolCatalog()

    expect(request).toHaveBeenCalledWith('/admin/ai/tools')
  })
})

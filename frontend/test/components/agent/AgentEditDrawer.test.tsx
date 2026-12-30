import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { App } from 'antd'
import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/agent', () => ({
  updateAgentBasic: vi.fn(),
  updateAgentCapabilities: vi.fn(),
  updateAgentCompaction: vi.fn(),
  updateAgentModels: vi.fn(),
  updateAgentPrompt: vi.fn(),
}))

vi.mock('@/api/ai', () => ({
  findModelById: vi.fn(),
}))

import { findModelById } from '@/api/ai'
import type { AgentDetail } from '@/api/types/agent'
import { CompactionMode, CompactionTriggerType } from '@/api/types/agent'
import { EnabledStatus } from '@/api/types/common'
import type { AiModel } from '@/api/types/ai'
import AgentEditDrawer from '@/components/agent/AgentEditDrawer'

const agent: AgentDetail = {
  id: 1,
  name: '测试智能体',
  description: '',
  icon: '',
  status: EnabledStatus.Enabled,
  sort: 0,
  modelId: 2,
  modelName: 'Deepseek Flash',
  modelChannelName: '默认通道',
  modelCount: 1,
  skillCount: 0,
  toolCount: 0,
  bound: false,
  updateTime: '2026-12-30T10:00:00+08:00',
  systemPrompt: '你是助手',
  models: [
    {
      modelId: 2,
      modelName: 'Deepseek Flash',
      channelName: '默认通道',
      isDefault: true,
      status: EnabledStatus.Enabled,
    },
  ],
  welcomeMessage: '',
  suggestedQuestions: [],
  skills: [],
  toolKeys: [],
  createTime: '2026-12-30T10:00:00+08:00',
  compactionConfig: {
    triggerType: CompactionTriggerType.TokenCount,
    triggerValue: 2440000,
    compactionMode: CompactionMode.Window,
    windowSize: 40,
    compactionPrompt: '',
  },
}

function renderDrawer() {
  vi.mocked(findModelById).mockResolvedValue({
    id: 2,
    contextWindowTokens: 262144,
  } as AiModel)
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(
    <QueryClientProvider client={client}>
      <App>
        <AgentEditDrawer agent={agent} onClose={() => undefined} onSaved={() => undefined} />
      </App>
    </QueryClientProvider>,
  )
}

describe('AgentEditDrawer 压缩配置', () => {
  it('切换触发方式后清空旧的触发值，不把 token 数当成百分比', async () => {
    renderDrawer()

    fireEvent.click(screen.getByRole('tab', { name: '压缩配置' }))

    await screen.findByText('预估 token 阈值')
    const activePane = () =>
      document.querySelector<HTMLElement>('[role=tabpanel]:not([aria-hidden="true"])')
    await waitFor(
      () => {
        expect(activePane()?.querySelector('.ant-select input')).toBeTruthy()
        expect(activePane()?.querySelector('.ant-input-number-input')).toBeTruthy()
      },
      { timeout: 5000 },
    )
    const triggerInput = activePane()?.querySelector<HTMLInputElement>('.ant-select input')
    const valueInput = activePane()?.querySelector<HTMLInputElement>('.ant-input-number-input')
    expect(valueInput).toHaveValue('2440000')

    fireEvent.mouseDown(triggerInput as HTMLInputElement)
    fireEvent.click(await screen.findByText('按上下文百分比', {}, { timeout: 5000 }))

    expect(activePane()?.querySelector<HTMLInputElement>('.ant-input-number-input')).toHaveValue('')
  }, 30000)

  it('模型摘要模式不展示保留窗口条数', async () => {
    renderDrawer()

    fireEvent.click(screen.getByRole('tab', { name: '压缩配置' }))

    const activePane = () =>
      document.querySelector<HTMLElement>('[role=tabpanel]:not([aria-hidden="true"])')
    await waitFor(
      () => {
        expect(activePane()?.querySelectorAll('.ant-select input').length).toBeGreaterThanOrEqual(2)
      },
      { timeout: 5000 },
    )
    expect(within(activePane() as HTMLElement).getByText('保留窗口条数')).toBeInTheDocument()

    const modeInput = activePane()?.querySelectorAll<HTMLInputElement>('.ant-select input')[1]
    fireEvent.mouseDown(modeInput as HTMLInputElement)
    fireEvent.click(
      await screen.findByText('模型摘要（对超出窗口的历史生成摘要）', {}, { timeout: 5000 }),
    )

    await waitFor(
      () => {
        expect(within(activePane() as HTMLElement).queryByText('保留窗口条数')).toBeNull()
      },
      { timeout: 5000 },
    )
    expect(within(activePane() as HTMLElement).getByText('压缩提示词')).toBeInTheDocument()
  }, 30000)
})

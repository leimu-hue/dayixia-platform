import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/channel', () => ({
  fetchChannelAccounts: vi.fn(),
  fetchChannelTypes: vi.fn(),
  updateChannelAccountStatus: vi.fn(),
  setChannelAccountAgentBinding: vi.fn(),
  createChannelAccount: vi.fn(),
  updateChannelAccount: vi.fn(),
}))

import { fetchChannelAccounts, fetchChannelTypes, updateChannelAccountStatus } from '@/api/channel'
import type { ChannelAccount, ChannelTypeDescriptor } from '@/api/types/channel'
import { EnabledStatus } from '@/api/types/common'
import ChannelConfigPage from '@/pages/admin/channel-config/ChannelConfigPage'

const mockedFetchAccounts = vi.mocked(fetchChannelAccounts)
const mockedFetchTypes = vi.mocked(fetchChannelTypes)
const mockedUpdateStatus = vi.mocked(updateChannelAccountStatus)

const descriptors: ChannelTypeDescriptor[] = [
  {
    type: 'PLATFORM',
    displayName: '平台',
    builtIn: true,
    manageable: false,
    credentialRequired: false,
    accountKeyPattern: '^platform-default$',
    credentialFields: [],
  },
  {
    type: 'QQ',
    displayName: 'QQ 机器人',
    builtIn: false,
    manageable: true,
    credentialRequired: true,
    accountKeyPattern: '^[A-Za-z0-9_.:-]{1,128}$',
    credentialFields: [
      { key: 'appId', label: 'App ID', required: true, maxLength: 128 },
      { key: 'appSecret', label: 'App Secret', required: true, maxLength: 2048 },
    ],
  },
]

const qqAccount: ChannelAccount = {
  id: 2,
  channelType: 'QQ',
  accountKey: 'bot-10001',
  displayName: 'QQ 机器人 10001',
  status: EnabledStatus.Enabled,
  sort: 0,
  builtIn: false,
  manageable: true,
  credentialConfigured: true,
  extParams: {},
  bound: true,
  boundAgentId: 1,
  boundAgentName: '代码助手',
  createTime: '2026-12-10 09:00:00',
  updateTime: '2026-12-10 09:00:00',
}

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MemoryRouter initialEntries={['/admin/channels']}>
          <ChannelConfigPage />
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>,
  )
}

describe('ChannelConfigPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchTypes.mockResolvedValue(descriptors)
    mockedFetchAccounts.mockResolvedValue({
      total: 1,
      page: 1,
      size: 10,
      list: [qqAccount],
    })
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('展示仅停用不删除说明，移除删除入口', async () => {
    renderPage()

    expect(
      await screen.findByText(/渠道账号仅支持停用，不支持删除；停用后保留绑定，对话将提示渠道不可用/),
    ).toBeInTheDocument()
    expect(await screen.findByText('QQ 机器人 10001')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '删除' })).not.toBeInTheDocument()
  })

  it('点击试聊同步以新标签页打开创建引导页', async () => {
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null)
    renderPage()

    const trialButton = await screen.findByRole('button', { name: '试聊' })
    fireEvent.click(trialButton)

    expect(openSpy).toHaveBeenCalledWith(
      '/projects/start?channelAccountId=2',
      '_blank',
      'noopener,noreferrer',
    )
  })

  it('停用有绑定的账号成功提示统一为渠道不可用', async () => {
    mockedUpdateStatus.mockResolvedValue(null)
    renderPage()

    const toggle = await screen.findByRole('switch')
    fireEvent.click(toggle)

    await waitFor(() =>
      expect(
        screen.getByText('渠道账号已停用；绑定保留，运行时会提示「渠道不可用」'),
      ).toBeInTheDocument(),
    )
    expect(mockedUpdateStatus).toHaveBeenCalledWith(2, EnabledStatus.Disabled)
  })
})

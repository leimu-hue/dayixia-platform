import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import type { ChannelAccount, ChannelTypeDescriptor } from '@/api/types/channel'
import { EnabledStatus } from '@/api/types/common'
import ChannelAccountTable from '@/components/channel/ChannelAccountTable'

const noop = () => {}

const platformDescriptor: ChannelTypeDescriptor = {
  type: 'PLATFORM',
  displayName: '平台',
  builtIn: true,
  manageable: false,
  credentialRequired: false,
  accountKeyPattern: '^platform-default$',
  credentialFields: [],
}

const qqDescriptor: ChannelTypeDescriptor = {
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
}

const platformAccount: ChannelAccount = {
  id: 1,
  channelType: 'PLATFORM',
  accountKey: 'platform-default',
  displayName: '平台用户端',
  status: EnabledStatus.Enabled,
  sort: 0,
  builtIn: true,
  manageable: false,
  credentialConfigured: false,
  extParams: {},
  bound: true,
  boundAgentId: 1,
  boundAgentName: '代码助手',
  createTime: '2026-12-10 09:00:00',
  updateTime: '2026-12-10 09:00:00',
}

const qqAccount: ChannelAccount = {
  ...platformAccount,
  id: 2,
  channelType: 'QQ',
  accountKey: 'bot-10001',
  displayName: 'QQ 机器人 10001',
  builtIn: false,
  manageable: true,
  credentialConfigured: true,
  bound: false,
  boundAgentId: null,
  boundAgentName: null,
}

const enabledBoundQq: ChannelAccount = {
  ...qqAccount,
  bound: true,
  boundAgentId: 1,
  boundAgentName: '代码助手',
}

const disabledBoundQq: ChannelAccount = {
  ...enabledBoundQq,
  status: EnabledStatus.Disabled,
}

function renderTable(accounts: ChannelAccount[], onTrial = vi.fn()) {
  render(
    <ChannelAccountTable
      accounts={accounts}
      total={accounts.length}
      page={1}
      size={10}
      loading={false}
      descriptors={[platformDescriptor, qqDescriptor]}
      query={{ keyword: '', channelType: undefined, status: undefined }}
      statusPendingId={null}
      onSearch={noop}
      onReset={noop}
      onPageChange={noop}
      onToggle={noop}
      onTrial={onTrial}
      onBind={noop}
      onEdit={noop}
    />,
  )
  return { onTrial }
}

describe('ChannelAccountTable', () => {
  it('展示账号标识、类型、凭证与绑定智能体', () => {
    renderTable([qqAccount])

    expect(screen.getByText('QQ 机器人 10001')).toBeInTheDocument()
    expect(screen.getByText('bot-10001 · #2')).toBeInTheDocument()
    expect(screen.getByText('QQ 机器人')).toBeInTheDocument()
    expect(screen.getByText('已配置')).toBeInTheDocument()
    expect(screen.getByText('未绑定')).toBeInTheDocument()
  })

  it('平台账号只读：不出现编辑，状态开关禁用', () => {
    renderTable([platformAccount])

    expect(screen.getByText('内置')).toBeInTheDocument()
    expect(screen.getAllByText('只读').length).toBeGreaterThan(0)
    expect(screen.queryByRole('button', { name: '编辑' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '删除' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: '绑定管理' })).toBeInTheDocument()
    expect(screen.getByRole('switch')).toBeDisabled()
  })

  it('已启用且已绑定的账号可点击试聊，且不出现删除按钮', () => {
    const { onTrial } = renderTable([enabledBoundQq])

    expect(screen.queryByRole('button', { name: '删除' })).not.toBeInTheDocument()
    const trialButton = screen.getByRole('button', { name: '试聊' })
    expect(trialButton).toBeEnabled()
    fireEvent.click(trialButton)
    expect(onTrial).toHaveBeenCalledWith(enabledBoundQq)
  })

  it('停用或未绑定账号的试聊按钮禁用并说明原因', () => {
    renderTable([disabledBoundQq, qqAccount])

    const trialButtons = screen.getAllByRole('button', { name: '试聊' })
    expect(trialButtons).toHaveLength(2)
    expect(trialButtons[0]).toBeDisabled()
    expect(trialButtons[1]).toBeDisabled()
  })

  it('不要求凭证的类型显示占位符，不当成未配置', () => {
    renderTable([platformAccount])

    expect(screen.getByLabelText('无需凭证')).toBeInTheDocument()
    expect(screen.queryByText('未配置')).not.toBeInTheDocument()
  })

  it('列表为空时只渲染表头，不出现账号行', () => {
    renderTable([])

    expect(screen.getByRole('table')).toBeInTheDocument()
    expect(screen.queryByText('平台用户端')).not.toBeInTheDocument()
  })

  it('查询表单带重置与查询按钮，提交后回传筛选条件', async () => {
    const onSearch = vi.fn()
    render(
      <ChannelAccountTable
        accounts={[]}
        total={0}
        page={1}
        size={10}
        loading={false}
        descriptors={[platformDescriptor, qqDescriptor]}
        query={{ keyword: '', channelType: undefined, status: undefined }}
        statusPendingId={null}
        onSearch={onSearch}
        onReset={noop}
        onPageChange={noop}
        onToggle={noop}
        onTrial={noop}
        onBind={noop}
        onEdit={noop}
      />,
    )

    fireEvent.change(screen.getByPlaceholderText('账号标识或展示名'), {
      target: { value: 'bot-10001' },
    })
    fireEvent.click(screen.getByRole('button', { name: /查\s*询/ }))

    await waitFor(() =>
      expect(onSearch).toHaveBeenCalledWith({
        keyword: 'bot-10001',
        channelType: undefined,
        status: undefined,
      }),
    )
  })

  it('点击重置时通知页面清空筛选', () => {
    const onReset = vi.fn()
    render(
      <ChannelAccountTable
        accounts={[]}
        total={0}
        page={1}
        size={10}
        loading={false}
        descriptors={[platformDescriptor, qqDescriptor]}
        query={{ keyword: 'bot', channelType: 'QQ', status: EnabledStatus.Enabled }}
        statusPendingId={null}
        onSearch={noop}
        onReset={onReset}
        onPageChange={noop}
        onToggle={noop}
        onTrial={noop}
        onBind={noop}
        onEdit={noop}
      />,
    )

    fireEvent.click(screen.getByRole('button', { name: /重\s*置/ }))

    expect(onReset).toHaveBeenCalled()
  })
})

import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  request: vi.fn(async () => null),
}))

import { request } from '@/api/client'
import * as channelApi from '@/api/channel'
import {
  createChannelAccount,
  fetchChannelAccounts,
  setChannelAccountAgentBinding,
  updateChannelAccountStatus,
} from '@/api/channel'
import { EnabledStatus } from '@/api/types/common'

describe('fetchChannelAccounts', () => {
  it('把筛选条件拼进查询串', async () => {
    vi.mocked(request).mockClear()

    await fetchChannelAccounts({
      page: 2,
      size: 20,
      channelType: 'QQ',
      status: EnabledStatus.Enabled,
      keyword: 'bot',
    })

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/channel-accounts?page=2&size=20&channelType=QQ&status=1&keyword=bot',
    )
  })

  it('省略可选筛选时不写空参数', async () => {
    vi.mocked(request).mockClear()

    await fetchChannelAccounts({ page: 1, size: 10 })

    expect(request).toHaveBeenCalledWith('/admin/ai/channel-accounts?page=1&size=10')
  })
})

describe('createChannelAccount', () => {
  it('以 JSON 提交账号与凭证', async () => {
    vi.mocked(request).mockClear()
    const payload = {
      channelType: 'QQ',
      accountKey: 'bot-10001',
      displayName: 'QQ 机器人 10001',
      credential: { appId: '102000001', appSecret: 'secret' },
      extParams: { sandbox: false },
      sort: 10,
    }

    await createChannelAccount(payload)

    expect(request).toHaveBeenCalledWith('/admin/ai/channel-accounts', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  })
})

describe('channel api exports', () => {
  it('不再导出删除渠道账号请求函数', () => {
    expect('deleteChannelAccount' in channelApi).toBe(false)
  })
})

describe('updateChannelAccountStatus', () => {
  it('状态走独立的 status 子路径', async () => {
    vi.mocked(request).mockClear()

    await updateChannelAccountStatus(7, EnabledStatus.Disabled)

    expect(request).toHaveBeenCalledWith('/admin/ai/channel-accounts/7/status', {
      method: 'PUT',
      body: JSON.stringify({ status: EnabledStatus.Disabled }),
    })
  })
})

describe('setChannelAccountAgentBinding', () => {
  it('绑定提交 agentId 与 bound', async () => {
    vi.mocked(request).mockClear()

    await setChannelAccountAgentBinding(3, { bound: true, agentId: 7 })

    expect(request).toHaveBeenCalledWith('/admin/ai/channel-accounts/3/agent-binding', {
      method: 'PUT',
      body: JSON.stringify({ bound: true, agentId: 7 }),
    })
  })

  it('解绑不携带 agentId', async () => {
    vi.mocked(request).mockClear()

    await setChannelAccountAgentBinding(3, { bound: false })

    expect(request).toHaveBeenCalledWith('/admin/ai/channel-accounts/3/agent-binding', {
      method: 'PUT',
      body: JSON.stringify({ bound: false }),
    })
  })
})

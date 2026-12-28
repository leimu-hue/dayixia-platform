import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/message', () => ({
  fetchMessages: vi.fn(),
  fetchUnreadMessageCount: vi.fn(),
  markMessageRead: vi.fn(),
  markAllMessagesRead: vi.fn(),
}))

import {
  fetchMessages,
  fetchUnreadMessageCount,
  markAllMessagesRead,
  markMessageRead,
} from '@/api/message'
import MessageBell from '@/components/common/message/MessageBell'
import type { MessageItem } from '@/api/types/message'

const mockedFetchMessages = vi.mocked(fetchMessages)
const mockedFetchUnread = vi.mocked(fetchUnreadMessageCount)
const mockedMarkRead = vi.mocked(markMessageRead)
const mockedMarkAllRead = vi.mocked(markAllMessagesRead)

const pendingMessage: MessageItem = {
  id: 1,
  channel: 'PLATFORM',
  bizType: 'USER_REVIEW_PENDING',
  bizId: 42,
  title: '新用户待审核',
  content: '新用户 dayixia_001 等待审核',
  read: false,
  createTime: '2026-12-27 10:00:00',
}

const approvedMessage: MessageItem = {
  id: 2,
  channel: 'PLATFORM',
  bizType: 'USER_APPROVED',
  bizId: 7,
  title: '账号审核已通过',
  content: '您的账号已审核通过，可以正常登录使用。',
  read: true,
  createTime: '2026-12-27 09:00:00',
}

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>
}

function renderBell() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <AntdApp>
        <MemoryRouter initialEntries={['/projects']}>
          <LocationProbe />
          <MessageBell />
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>,
  )
}

describe('MessageBell', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchUnread.mockResolvedValue(1)
    mockedFetchMessages.mockResolvedValue({
      total: 2,
      page: 1,
      size: 10,
      list: [pendingMessage, approvedMessage],
    })
  })

  it('展示未读角标，打开抽屉加载消息、单条已读与去审核跳转', async () => {
    mockedMarkRead.mockResolvedValue(null)
    renderBell()

    const bell = await screen.findByRole('button', { name: '平台消息，1 条未读' })
    fireEvent.click(bell)

    expect(await screen.findByText('新用户待审核')).toBeInTheDocument()
    expect(screen.getByText('新用户 dayixia_001 等待审核')).toBeInTheDocument()
    expect(mockedFetchMessages).toHaveBeenCalledWith({ page: 1, size: 10 })

    // 只有待审核通知展示「去审核」，审核通过通知不展示
    expect(screen.getAllByRole('button', { name: '去审核' })).toHaveLength(1)

    fireEvent.click(screen.getByRole('button', { name: /新用户待审核/ }))

    await waitFor(() => expect(mockedMarkRead).toHaveBeenCalledWith(1))
    await waitFor(() =>
      expect(screen.queryByText('未读')).not.toBeInTheDocument(),
    )

    fireEvent.click(screen.getByRole('button', { name: '去审核' }))
    await waitFor(() =>
      expect(screen.getByTestId('location')).toHaveTextContent('/admin/users?id=42'),
    )
  })

  it('全部已读调用接口并刷新消息，无未读时按钮禁用', async () => {
    mockedFetchUnread.mockResolvedValue(0)
    mockedMarkAllRead.mockResolvedValue(null)
    renderBell()

    fireEvent.click(await screen.findByRole('button', { name: '平台消息' }))
    const readAll = await screen.findByRole('button', { name: /全部已读/ })
    expect(readAll).toBeDisabled()
    expect(await screen.findByText('新用户待审核')).toBeInTheDocument()
  })

  it('未读时全部已读可用并调用接口', async () => {
    mockedMarkAllRead.mockResolvedValue(null)
    renderBell()

    fireEvent.click(await screen.findByRole('button', { name: '平台消息，1 条未读' }))
    const readAll = await screen.findByRole('button', { name: /全部已读/ })
    expect(readAll).toBeEnabled()
    fireEvent.click(readAll)

    await waitFor(() => expect(mockedMarkAllRead).toHaveBeenCalledTimes(1))
  })

  it('分页时展示加载更多并在加载完后提示没有更多', async () => {
    mockedFetchUnread.mockResolvedValue(0)
    mockedFetchMessages.mockImplementation(({ page }) =>
      Promise.resolve(
        page === 1
          ? {
              total: 11,
              page: 1,
              size: 10,
              list: Array.from({ length: 10 }, (_, index) => ({
                ...approvedMessage,
                id: 100 + index,
                title: `消息 ${index + 1}`,
              })),
            }
          : {
              total: 11,
              page: 2,
              size: 10,
              list: [{ ...approvedMessage, id: 200, title: '第十一条' }],
            },
      ),
    )
    renderBell()

    fireEvent.click(await screen.findByRole('button', { name: '平台消息' }))
    expect(await screen.findByText('消息 1')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /加载更多/ }))
    expect(await screen.findByText('第十一条')).toBeInTheDocument()

    await waitFor(() => expect(mockedFetchMessages).toHaveBeenCalledWith({ page: 2, size: 10 }))
    expect(await screen.findByText('没有更多了')).toBeInTheDocument()
  })

  it('列表加载失败时在抽屉内展示错误与重试', async () => {
    mockedFetchUnread.mockResolvedValue(0)
    mockedFetchMessages.mockRejectedValue(new Error('network'))
    renderBell()

    fireEvent.click(await screen.findByRole('button', { name: '平台消息' }))

    expect(await screen.findByText('消息加载失败')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /重\s*试/ })).toBeInTheDocument()
  })
})

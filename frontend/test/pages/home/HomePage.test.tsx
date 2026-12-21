import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

vi.mock('@/api/project', () => ({
  createBlankProject: vi.fn(),
  fetchProjectChannels: vi.fn(),
}))

import { ApiError } from '@/api/errors'
import { createBlankProject, fetchProjectChannels } from '@/api/project'
import {
  InitSource,
  InitStatus,
  type ProjectChannelOption,
  type ProjectDetail,
} from '@/api/types/project'
import { useAuth } from '@/context/AuthContext'
import HomePage from '@/pages/home/HomePage'

const mockedUseAuth = vi.mocked(useAuth)
const mockedCreateBlankProject = vi.mocked(createBlankProject)
const mockedFetchProjectChannels = vi.mocked(fetchProjectChannels)

const platformChannel: ProjectChannelOption = {
  id: 1,
  channelType: 'PLATFORM',
  accountKey: 'platform-default',
  displayName: '平台用户端',
  isDefault: true,
}

function LocationProbe() {
  const location = useLocation()
  const state = location.state as { initialPrompt?: string } | null
  return (
    <div data-testid="location">
      {location.pathname}
      {location.search}::{state?.initialPrompt ?? ''}
    </div>
  )
}

function renderHome(initialEntry = '/') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <App>
        <MemoryRouter initialEntries={[initialEntry]}>
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/login" element={<LocationProbe />} />
            <Route path="/projects/:id" element={<LocationProbe />} />
          </Routes>
        </MemoryRouter>
      </App>
    </QueryClientProvider>,
  )
}

const createdProject: ProjectDetail = {
  id: 9,
  name: '新项目',
  description: '',
  initSource: InitSource.Blank,
  initStatus: InitStatus.Ready,
  sessionCount: 1,
  activeSessionId: 90,
  initErrorCode: 0,
  initError: '',
  createTime: '2026-12-14 11:00:00',
  updateTime: '2026-12-14 11:00:00',
}

describe('HomePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchProjectChannels.mockResolvedValue([platformChannel])
    mockedUseAuth.mockReturnValue({
      user: null,
      status: 'anonymous',
    } as ReturnType<typeof useAuth>)
  })

  it('使用自研 Conversation Composer 与标题渲染首页', () => {
    renderHome()

    expect(screen.getByText('想搭点什么？')).toBeInTheDocument()
    expect(screen.getByText('一句话描述想搭的应用，其余的交给搭一下。')).toBeInTheDocument()
    expect(screen.getByText('你好，访客')).toBeInTheDocument()
    expect(screen.getByText('网页')).toBeInTheDocument()
    expect(screen.getByText('小程序')).toBeInTheDocument()
    expect(screen.getByText('工具')).toBeInTheDocument()
    expect(screen.getByText('游戏')).toBeInTheDocument()
    expect(screen.getByRole('group', { name: '应用类型' })).toBeInTheDocument()
  })

  it('已登录用户输入内容后快捷创建项目并带着首条提示进入会话界面', async () => {
    mockedUseAuth.mockReturnValue({
      user: {
        id: 2,
        username: 'xiaoming',
        email: 'xiaoming@example.com',
        nickname: '小明',
        avatar: '',
        role: 'user',
      },
      status: 'authenticated',
    } as ReturnType<typeof useAuth>)
    mockedCreateBlankProject.mockResolvedValue(createdProject)
    const prompt = '做一个社区宠物医院的预约小程序，能选医生和时间段，还可以查看评价'

    renderHome()
    fireEvent.change(screen.getByLabelText('创作输入'), { target: { value: prompt } })
    fireEvent.click(screen.getByRole('button', { name: '发送' }))

    await waitFor(() =>
      expect(mockedCreateBlankProject).toHaveBeenCalledWith({
        name: Array.from(prompt).slice(0, 30).join(''),
        channelAccountId: 1,
      }),
    )
    expect(await screen.findByTestId('location')).toHaveTextContent(`/projects/9::${prompt}`)
  })

  it('输入为空或仅空白时禁用发送按钮且不发起创建', async () => {
    mockedUseAuth.mockReturnValue({
      user: {
        id: 2,
        username: 'xiaoming',
        email: 'xiaoming@example.com',
        nickname: '小明',
        avatar: '',
        role: 'user',
      },
      status: 'authenticated',
    } as ReturnType<typeof useAuth>)
    renderHome()

    const sendButton = screen.getByRole('button', { name: '发送' })
    expect(sendButton).toBeDisabled()
    fireEvent.change(screen.getByLabelText('创作输入'), { target: { value: '   ' } })
    expect(sendButton).toBeDisabled()
    fireEvent.keyDown(screen.getByLabelText('创作输入'), { key: 'Enter' })
    expect(mockedCreateBlankProject).not.toHaveBeenCalled()
  })

  it('可用渠道加载失败时提示错误且保留输入，不发起创建', async () => {
    mockedUseAuth.mockReturnValue({
      user: {
        id: 2,
        username: 'xiaoming',
        email: 'xiaoming@example.com',
        nickname: '小明',
        avatar: '',
        role: 'user',
      },
      status: 'authenticated',
    } as ReturnType<typeof useAuth>)
    mockedFetchProjectChannels.mockRejectedValue(new ApiError(50000, '系统繁忙'))
    renderHome()

    const input = screen.getByLabelText('创作输入')
    fireEvent.change(input, { target: { value: '做一个记账工具' } })
    fireEvent.click(screen.getByRole('button', { name: '发送' }))

    expect(await screen.findByText('系统繁忙')).toBeInTheDocument()
    expect(input).toHaveValue('做一个记账工具')
    expect(mockedCreateBlankProject).not.toHaveBeenCalled()
  })

  it('未登录用户提交内容时跳转登录页并保留回跳首页', async () => {
    renderHome()
    fireEvent.change(screen.getByLabelText('创作输入'), { target: { value: '做一个记账工具' } })
    fireEvent.click(screen.getByRole('button', { name: '发送' }))

    expect(await screen.findByTestId('location')).toHaveTextContent('/login?redirect=%2F')
    expect(mockedCreateBlankProject).not.toHaveBeenCalled()
    expect(mockedFetchProjectChannels).not.toHaveBeenCalled()
  })
})

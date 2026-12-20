import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

vi.mock('@/api/project', () => ({
  createBlankProject: vi.fn(),
}))

vi.mock('@ant-design/agentic-ui/dist/MarkdownInputField/MarkdownInputField.js', () => ({
  MarkdownInputField: (props: {
    value?: string
    onChange?: (value: string) => void
    onSend?: (value: string) => Promise<void>
    placeholder?: string
    toolsRender?: () => ReactNode
  }) => (
    <div>
      {props.toolsRender?.()}
      <textarea
        aria-label="创作输入"
        placeholder={props.placeholder}
        value={props.value ?? ''}
        onChange={(event) => props.onChange?.(event.target.value)}
        onKeyDown={(event) => {
          if (event.key === 'Enter' && !event.shiftKey) {
            event.preventDefault()
            void props.onSend?.(props.value ?? '')
          }
        }}
      />
      <button type="button" onClick={() => void props.onSend?.(props.value ?? '')}>
        发送
      </button>
    </div>
  ),
}))

import { createBlankProject } from '@/api/project'
import { InitSource, InitStatus, type ProjectDetail } from '@/api/types/project'
import { useAuth } from '@/context/AuthContext'
import HomePage from '@/pages/home/HomePage'

const mockedUseAuth = vi.mocked(useAuth)
const mockedCreateBlankProject = vi.mocked(createBlankProject)

function LocationProbe() {
  const location = useLocation()
  const state = location.state as { initialPrompt?: string } | null
  return (
    <div data-testid="location">
      {location.pathname}::{state?.initialPrompt ?? ''}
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
    mockedUseAuth.mockReturnValue({
      user: null,
      status: 'anonymous',
    } as ReturnType<typeof useAuth>)
  })

  it('使用 agentic-ui 对话启动组件与 Markdown 输入框渲染首页', () => {
    renderHome()

    expect(screen.getByText('想搭点什么？')).toBeInTheDocument()
    expect(screen.getByText('一句话描述想搭的应用，其余的交给搭一下。')).toBeInTheDocument()
    expect(screen.getByText('你好，访客')).toBeInTheDocument()
    expect(screen.getByText('网页')).toBeInTheDocument()
    expect(screen.getByText('小程序')).toBeInTheDocument()
    expect(screen.getByText('工具')).toBeInTheDocument()
    expect(screen.getByText('游戏')).toBeInTheDocument()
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
      }),
    )
    expect(await screen.findByTestId('location')).toHaveTextContent(`/projects/9::${prompt}`)
  })

  it('未登录用户提交内容时跳转登录页并保留回跳首页', async () => {
    renderHome()
    fireEvent.change(screen.getByLabelText('创作输入'), { target: { value: '做一个记账工具' } })
    fireEvent.click(screen.getByRole('button', { name: '发送' }))

    expect(await screen.findByTestId('location')).toHaveTextContent('/login')
    expect(mockedCreateBlankProject).not.toHaveBeenCalled()
  })
})

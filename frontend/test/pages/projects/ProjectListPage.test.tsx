import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/project', () => ({
  fetchProjects: vi.fn(),
  fetchProjectChannels: vi.fn(async () => [
    {
      id: 1,
      channelType: 'PLATFORM',
      accountKey: 'platform-default',
      displayName: '平台用户端',
      isDefault: true,
    },
  ]),
  createBlankProject: vi.fn(),
  createZipProject: vi.fn(),
  createGithubProject: vi.fn(),
  updateProject: vi.fn(),
  deleteProject: vi.fn(),
  retryProjectInit: vi.fn(),
}))

import { ApiError } from '@/api/client'
import {
  createBlankProject,
  deleteProject,
  fetchProjects,
  retryProjectInit,
  updateProject,
} from '@/api/project'
import {
  InitSource,
  InitStatus,
  type ProjectDetail,
  type ProjectPageResult,
  type ProjectSummary,
} from '@/api/types/project'
import ProjectListPage from '@/pages/projects/ProjectListPage'

const mockedFetchProjects = vi.mocked(fetchProjects)

const readyProject: ProjectSummary = {
  id: 1,
  name: '渠道接入说明',
  description: '整理新渠道接入的前置条件与联调清单',
  initStatus: InitStatus.Ready,
  initSource: InitSource.Github,
  sessionCount: 2,
  createTime: '2026-12-14 10:00:00',
  updateTime: '2026-12-14 10:31:00',
}

const importingProject: ProjectSummary = {
  ...readyProject,
  id: 2,
  name: '客服话术库',
  description: '从历史工单里抽出的高频问题与标准答复',
  initStatus: InitStatus.Importing,
  initSource: InitSource.Zip,
  sessionCount: 1,
}

const failedProject: ProjectSummary = {
  ...readyProject,
  id: 3,
  name: '示例仓库',
  description: '同事分享的开源项目，导入时连接中断，可重试。',
  initStatus: InitStatus.Failed,
  sessionCount: 1,
}

const detail: ProjectDetail = {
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

function pageResult(list: ProjectSummary[], total = list.length, size = 20): ProjectPageResult {
  return { total, page: 1, size, list }
}

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>
}

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MemoryRouter initialEntries={['/projects']}>
          <Routes>
            <Route path="/projects" element={<ProjectListPage />} />
            <Route path="/projects/:id" element={<LocationProbe />} />
          </Routes>
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>,
  )
}

function confirmDialog(text: string): HTMLElement {
  const node = screen.getByText(text)
  const root = node.closest('.ant-modal-confirm')
  if (!(root instanceof HTMLElement)) throw new Error('未找到确认弹窗')
  return root
}

describe('ProjectListPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('展示项目列表与配额，搜索走服务端 keyword 且配额总数不随关键字变小', async () => {
    mockedFetchProjects.mockImplementation(async (params) => {
      if (params.size === 1) return pageResult([readyProject], 3, 1)
      if (params.keyword === '渠道') return pageResult([readyProject], 1, params.size)
      if (params.keyword === '不存在') return pageResult([], 0, params.size)
      return pageResult([readyProject, importingProject, failedProject], 3, params.size)
    })
    renderPage()

    expect(await screen.findByText('渠道接入说明')).toBeInTheDocument()
    expect(screen.getByText('我的项目')).toBeInTheDocument()
    expect(
      screen.getByText('个人工作区 · 项目承载会话与项目文件，具体能做什么由智能体决定'),
    ).toBeInTheDocument()
    expect(screen.getByText('3 / 20 个项目')).toBeInTheDocument()
    expect(screen.getByText('按更新时间排序')).toBeInTheDocument()
    expect(screen.getByText('客服话术库')).toBeInTheDocument()
    expect(screen.getByText('示例仓库')).toBeInTheDocument()

    const searchInput = screen.getByPlaceholderText('搜索项目名称或描述')
    fireEvent.change(searchInput, { target: { value: '渠道' } })

    await waitFor(() =>
      expect(mockedFetchProjects).toHaveBeenCalledWith({
        page: 1,
        size: 20,
        keyword: '渠道',
      }),
    )
    await waitFor(() =>
      expect(mockedFetchProjects).toHaveBeenCalledWith({ page: 1, size: 1 }),
    )
    expect(await screen.findByText('3 / 20 个项目')).toBeInTheDocument()

    fireEvent.change(searchInput, { target: { value: '不存在' } })
    expect(await screen.findByText('没有匹配的项目')).toBeInTheDocument()
    expect(screen.queryByText('渠道接入说明')).toBeNull()
  })

  it('没有项目时展示空态与新建入口', async () => {
    mockedFetchProjects.mockResolvedValue(pageResult([], 0, 20))
    renderPage()

    expect(await screen.findByText('还没有项目')).toBeInTheDocument()
    expect(
      screen.getByText('项目是会话与文件的容器：可以空白创建，也可以从压缩包或 GitHub 仓库导入。'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /新建第一个项目/ })).toBeInTheDocument()
  })

  it('列表加载失败时展示错误文案并支持重试', async () => {
    mockedFetchProjects
      .mockRejectedValueOnce(new ApiError(-1, '网络异常，请稍后重试'))
      .mockResolvedValueOnce(pageResult([readyProject]))
    renderPage()

    expect(await screen.findByText('项目列表加载失败')).toBeInTheDocument()
    expect(screen.getByText('网络异常，请稍后重试')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /重\s*试/ }))

    expect(await screen.findByText('渠道接入说明')).toBeInTheDocument()
  })

  it('点击卡片或打开按钮进入项目工作台', async () => {
    mockedFetchProjects.mockResolvedValue(pageResult([readyProject]))
    renderPage()

    const cardButton = await screen.findByRole('button', { name: '打开项目 渠道接入说明' })
    fireEvent.click(cardButton)

    expect(await screen.findByTestId('location')).toHaveTextContent('/projects/1')
  })

  it('新建项目成功后关闭弹窗并刷新列表', async () => {
    mockedFetchProjects.mockResolvedValue(pageResult([], 0, 20))
    vi.mocked(createBlankProject).mockResolvedValue(detail)
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: /新建第一个项目/ }))
    expect(await screen.findByRole('dialog', { name: '新建项目' })).toBeInTheDocument()
    const createButton = screen.getByRole('button', { name: /创\s*建/ })
    await waitFor(() => expect(createButton).toBeEnabled())
    fireEvent.change(screen.getByLabelText('项目名称'), { target: { value: '新项目' } })
    const callsBeforeCreate = mockedFetchProjects.mock.calls.length
    fireEvent.click(createButton)

    await waitFor(() =>
      expect(createBlankProject).toHaveBeenCalledWith({
        name: '新项目',
        description: '',
        channelAccountId: 1,
      }),
    )
    expect(await screen.findByText('项目已创建')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('dialog', { name: '新建项目' })).toBeNull())
    await waitFor(() =>
      expect(mockedFetchProjects.mock.calls.length).toBeGreaterThan(callsBeforeCreate),
    )
  })

  it('重命名项目成功提示并关闭弹窗；重名时保留弹窗并提示', async () => {
    mockedFetchProjects.mockResolvedValue(pageResult([readyProject]))
    vi.mocked(updateProject).mockResolvedValueOnce({ ...detail, id: 1, name: '新名称' })
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: /重\s*命\s*名/ }))
    const input = screen.getByLabelText('项目名称（1–64 字）')
    fireEvent.change(input, { target: { value: '新名称' } })
    fireEvent.click(screen.getByRole('button', { name: /保\s*存/ }))

    await waitFor(() => expect(updateProject).toHaveBeenCalledWith(1, { name: '新名称' }))
    expect(await screen.findByText('已重命名')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByLabelText('项目名称（1–64 字）')).toBeNull())

    vi.mocked(updateProject).mockRejectedValueOnce(new ApiError(40910, '项目名称已存在'))
    fireEvent.click(await screen.findByRole('button', { name: /重\s*命\s*名/ }))
    fireEvent.click(screen.getByRole('button', { name: /保\s*存/ }))
    expect(await screen.findByText('项目名称已存在')).toBeInTheDocument()
    expect(screen.getByLabelText('项目名称（1–64 字）')).toBeInTheDocument()
  })

  it('确认删除后调用删除接口并提示文件后台清理', async () => {
    mockedFetchProjects.mockResolvedValue(pageResult([readyProject]))
    vi.mocked(deleteProject).mockResolvedValue(null)
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: /删\s*除/ }))
    const dialog = confirmDialog(
      '删除后项目文件将一并清理，该操作不可恢复。会话与消息记录也会随之关闭。',
    )
    expect(within(dialog).getAllByText('删除项目').length).toBeGreaterThan(0)
    fireEvent.click(within(dialog).getByRole('button', { name: /删\s*除/ }))

    await waitFor(() => expect(deleteProject).toHaveBeenCalledWith(1))
    expect(await screen.findByText('项目已删除，文件将在后台清理')).toBeInTheDocument()
  })

  it('失败项目可重试导入并提示重新提交', async () => {
    mockedFetchProjects.mockResolvedValue(pageResult([failedProject]))
    vi.mocked(retryProjectInit).mockResolvedValue({
      ...detail,
      id: 3,
      name: '示例仓库',
      initStatus: InitStatus.Importing,
      initSource: InitSource.Github,
    })
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: /重试导入/ }))

    await waitFor(() => expect(retryProjectInit).toHaveBeenCalledWith(3))
    expect(await screen.findByText('已重新提交导入')).toBeInTheDocument()
  })
})

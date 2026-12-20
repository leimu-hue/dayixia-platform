import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/project', () => ({
  fetchAdminProjects: vi.fn(),
  fetchAdminProject: vi.fn(),
}))

import { ApiError } from '@/api/client'
import { fetchAdminProject, fetchAdminProjects } from '@/api/project'
import {
  InitSource,
  InitStatus,
  SessionStatus,
  type AdminProjectDetail,
  type AdminProjectVO,
} from '@/api/types/project'
import AdminProjectsPage from '@/pages/admin/AdminProjectsPage'

const mockedFetchProjects = vi.mocked(fetchAdminProjects)
const mockedFetchDetail = vi.mocked(fetchAdminProject)

const adminProject: AdminProjectVO = {
  id: 1,
  name: '渠道接入说明',
  ownerUserId: 1,
  ownerUsername: 'leimu',
  initStatus: InitStatus.Ready,
  sessionCount: 2,
  createTime: '2026-12-14 09:00:00',
  updateTime: '2026-12-14 10:31:00',
}

const adminDetail: AdminProjectDetail = {
  id: 1,
  name: '渠道接入说明',
  description: '整理新渠道接入的前置条件与联调清单',
  initSource: InitSource.Github,
  initStatus: InitStatus.Ready,
  sessionCount: 2,
  createTime: '2026-12-14 09:00:00',
  updateTime: '2026-12-14 10:31:00',
  owner: { userId: 1, username: 'leimu' },
  sessions: [
    {
      id: 101,
      title: '仓库结构梳理',
      status: SessionStatus.Active,
      lastMessageAt: '2026-12-14 10:31:00',
      createTime: '2026-12-14 09:00:00',
      updateTime: '2026-12-14 10:31:00',
    },
    {
      id: 102,
      title: '依赖升级评估',
      status: SessionStatus.History,
      lastMessageAt: null,
      createTime: '2026-12-11 09:00:00',
      updateTime: '2026-12-12 16:40:00',
    },
  ],
}

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>
}

function renderPage(initialEntry = '/admin/projects') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MemoryRouter initialEntries={[initialEntry]}>
          <LocationProbe />
          <Routes>
            <Route path="/admin/projects" element={<AdminProjectsPage />} />
          </Routes>
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>,
  )
}

describe('AdminProjectsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchProjects.mockResolvedValue({ total: 1, page: 1, size: 10, list: [adminProject] })
    mockedFetchDetail.mockResolvedValue(adminDetail)
  })

  it('展示只读页头、元数据列表与分页统计，且不出现来源列', async () => {
    renderPage()

    expect(await screen.findByText('渠道接入说明')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '项目管理' })).toBeInTheDocument()
    expect(screen.getByText('只读')).toBeInTheDocument()
    expect(
      screen.getByText('可查看项目与会话的元数据；消息内容与项目文件不开放，且不提供任何写入入口'),
    ).toBeInTheDocument()
    expect(
      screen.getByText('管理端仅有查询接口。若需要处理异常项目，请让属主在自己的工作区操作。'),
    ).toBeInTheDocument()
    expect(screen.getByText('#1')).toBeInTheDocument()
    expect(screen.getByText('leimu')).toBeInTheDocument()
    expect(screen.getByText('就绪')).toBeInTheDocument()
    expect(screen.getByText('2026-12-14 10:31:00')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '查看' })).toBeInTheDocument()
    expect(await screen.findByText('共 1 个项目')).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: '来源' })).toBeNull()
    expect(mockedFetchProjects).toHaveBeenCalledWith({ page: 1, size: 10 })
  })

  it('从 URL 还原分页与筛选条件，提交后写回 URL 并请求服务端', async () => {
    mockedFetchProjects.mockResolvedValue({ total: 0, page: 2, size: 10, list: [] })
    renderPage('/admin/projects?page=2&keyword=渠道&ownerUserId=7')

    await waitFor(() =>
      expect(mockedFetchProjects).toHaveBeenCalledWith({
        page: 2,
        size: 10,
        keyword: '渠道',
        ownerUserId: 7,
      }),
    )
    expect(await screen.findByText('没有匹配的项目')).toBeInTheDocument()
    const keywordInput = screen.getByPlaceholderText('项目名称')
    const ownerInput = await screen.findByPlaceholderText('按用户 ID 精确筛选')
    expect(keywordInput).toHaveValue('渠道')
    await waitFor(() => expect(ownerInput).toHaveValue('7'))

    fireEvent.change(keywordInput, { target: { value: '新关键字' } })
    fireEvent.change(ownerInput, { target: { value: '9' } })
    fireEvent.click(screen.getByRole('button', { name: /查\s*询/ }))

    await waitFor(() =>
      expect(mockedFetchProjects).toHaveBeenLastCalledWith({
        page: 1,
        size: 10,
        keyword: '新关键字',
        ownerUserId: 9,
      }),
    )
    await waitFor(() => {
      const location = screen.getByTestId('location').textContent ?? ''
      expect(location).toContain('/admin/projects?')
      expect(location).toContain(`keyword=${encodeURIComponent('新关键字')}`)
      expect(location).toContain('ownerUserId=9')
      expect(location).not.toContain('page=2')
    })
  })

  it('重置清空筛选条件与 URL 参数', async () => {
    renderPage('/admin/projects?page=3&keyword=渠道&ownerUserId=7')
    await waitFor(() =>
      expect(mockedFetchProjects).toHaveBeenCalledWith({
        page: 3,
        size: 10,
        keyword: '渠道',
        ownerUserId: 7,
      }),
    )

    fireEvent.click(screen.getByRole('button', { name: /重\s*置/ }))

    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/admin/projects'))
    await waitFor(() =>
      expect(mockedFetchProjects).toHaveBeenLastCalledWith({ page: 1, size: 10 }),
    )
  })

  it('点击查看按需加载项目详情并展示只读抽屉与会话元数据', async () => {
    renderPage()
    await screen.findByText('渠道接入说明')

    fireEvent.click(screen.getByRole('button', { name: '查看' }))

    await waitFor(() => expect(mockedFetchDetail).toHaveBeenCalledWith(1))
    const drawer = await screen.findByRole('dialog')
    expect(
      await within(drawer).findByText(
        '管理端只提供项目与会话的元数据。消息正文、工具结果与项目文件均不在此开放。',
      ),
    ).toBeInTheDocument()
    expect(within(drawer).getByText('项目 ID')).toBeInTheDocument()
    expect(within(drawer).getByText('所属用户')).toBeInTheDocument()
    expect(within(drawer).getByText('来源')).toBeInTheDocument()
    expect(within(drawer).getByText('GitHub')).toBeInTheDocument()
    expect(within(drawer).getByText('导入状态')).toBeInTheDocument()
    expect(within(drawer).getByText('2 个')).toBeInTheDocument()
    expect(within(drawer).getByText('整理新渠道接入的前置条件与联调清单')).toBeInTheDocument()
    expect(within(drawer).getByText('会话列表')).toBeInTheDocument()
    expect(within(drawer).getByText('仓库结构梳理')).toBeInTheDocument()
    expect(within(drawer).getByText('依赖升级评估')).toBeInTheDocument()
    expect(within(drawer).getByText('历史')).toBeInTheDocument()
    expect(within(drawer).getByText('仅展示会话元数据，不包含任何消息内容。')).toBeInTheDocument()
    expect(
      within(drawer).getByText('管理端无编辑入口；如需处理异常，请联系属主在其工作区操作'),
    ).toBeInTheDocument()
  })

  it('项目没有会话时抽屉给出空态', async () => {
    mockedFetchDetail.mockResolvedValue({ ...adminDetail, sessions: [], sessionCount: 0 })
    renderPage()
    await screen.findByText('渠道接入说明')

    fireEvent.click(screen.getByRole('button', { name: '查看' }))

    expect(await screen.findByText('该项目暂无会话')).toBeInTheDocument()
  })

  it('详情加载失败时展示错误文案', async () => {
    mockedFetchDetail.mockRejectedValue(new ApiError(40410, '项目不存在'))
    renderPage()
    await screen.findByText('渠道接入说明')

    fireEvent.click(screen.getByRole('button', { name: '查看' }))

    expect(await screen.findByText('项目详情加载失败')).toBeInTheDocument()
    expect(screen.getByText('项目不存在')).toBeInTheDocument()
  })
})

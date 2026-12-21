import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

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
import ProjectStartPage from '@/pages/projects/ProjectStartPage'

const mockedCreateBlankProject = vi.mocked(createBlankProject)
const mockedFetchProjectChannels = vi.mocked(fetchProjectChannels)

const platformChannel: ProjectChannelOption = {
  id: 1,
  channelType: 'PLATFORM',
  accountKey: 'platform-default',
  displayName: '平台用户端',
  isDefault: true,
}

const qqChannel: ProjectChannelOption = {
  id: 2,
  channelType: 'QQ',
  accountKey: 'bot-10001',
  displayName: 'QQ 机器人 10001',
  isDefault: false,
}

const createdProject: ProjectDetail = {
  id: 9,
  name: '试聊 · 平台用户端',
  description: '',
  initSource: InitSource.Blank,
  initStatus: InitStatus.Ready,
  sessionCount: 1,
  activeSessionId: 90,
  initErrorCode: 0,
  initError: '',
  createTime: '2026-12-21 10:00:00',
  updateTime: '2026-12-21 10:00:00',
}

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}</div>
}

function renderStart(initialEntry: string, strict = false) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  const content = (
    <QueryClientProvider client={client}>
      <AntdApp>
        <MemoryRouter initialEntries={[initialEntry]}>
          <Routes>
            <Route
              path="/projects/start"
              element={
                <>
                  <LocationProbe />
                  <ProjectStartPage />
                </>
              }
            />
            <Route path="/projects/:id" element={<LocationProbe />} />
            <Route path="/projects" element={<LocationProbe />} />
          </Routes>
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>
  )
  return render(strict ? <StrictMode>{content}</StrictMode> : content)
}

describe('ProjectStartPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchProjectChannels.mockResolvedValue([platformChannel, qqChannel])
    mockedCreateBlankProject.mockResolvedValue(createdProject)
  })

  it('按渠道账号创建普通项目并以试聊名称跳转项目工作台', async () => {
    renderStart('/projects/start?channelAccountId=1')

    await waitFor(() =>
      expect(mockedCreateBlankProject).toHaveBeenCalledWith({
        name: '试聊 · 平台用户端',
        channelAccountId: 1,
      }),
    )
    expect(await screen.findByTestId('location')).toHaveTextContent('/projects/9')
  })

  it('重名时追加序号重试', async () => {
    mockedFetchProjectChannels.mockResolvedValue([qqChannel])
    mockedCreateBlankProject
      .mockRejectedValueOnce(new ApiError(40910, '项目名称已存在'))
      .mockResolvedValueOnce({ ...createdProject, name: '试聊 · QQ 机器人 10001 2' })

    renderStart('/projects/start?channelAccountId=2')

    await waitFor(() => expect(mockedCreateBlankProject).toHaveBeenCalledTimes(2))
    expect(mockedCreateBlankProject).toHaveBeenNthCalledWith(1, {
      name: '试聊 · QQ 机器人 10001',
      channelAccountId: 2,
    })
    expect(mockedCreateBlankProject).toHaveBeenNthCalledWith(2, {
      name: '试聊 · QQ 机器人 10001 2',
      channelAccountId: 2,
    })
    expect(await screen.findByTestId('location')).toHaveTextContent('/projects/9')
  })

  it('非重名错误不自动重试，展示错误并支持手动重试', async () => {
    mockedCreateBlankProject
      .mockRejectedValueOnce(new ApiError(42237, '项目数量已达上限'))
      .mockResolvedValueOnce(createdProject)

    renderStart('/projects/start?channelAccountId=1')

    expect(await screen.findByText('项目数量已达上限')).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('创建项目失败')
    expect(mockedCreateBlankProject).toHaveBeenCalledTimes(1)
    fireEvent.click(screen.getByRole('button', { name: /重\s*试/ }))
    await waitFor(() => expect(mockedCreateBlankProject).toHaveBeenCalledTimes(2))
    expect(await screen.findByTestId('location')).toHaveTextContent('/projects/9')
  })

  it('连续 20 次名称冲突后停止重试并展示错误', async () => {
    mockedCreateBlankProject.mockRejectedValue(new ApiError(40910, '项目名称已存在'))

    renderStart('/projects/start?channelAccountId=1')

    expect(await screen.findByText('项目名称已存在')).toBeInTheDocument()
    expect(mockedCreateBlankProject).toHaveBeenCalledTimes(20)
  })

  it.each(['/projects/start', '/projects/start?channelAccountId=abc', '/projects/start?channelAccountId=0'])(
    '缺少或非法渠道参数时直接进入错误态且不请求接口：%s',
    async (entry) => {
      renderStart(entry)

      expect(await screen.findByText('缺少有效的渠道账号参数')).toBeInTheDocument()
      expect(mockedFetchProjectChannels).not.toHaveBeenCalled()
      expect(mockedCreateBlankProject).not.toHaveBeenCalled()
    },
  )

  it('渠道不在当前身份可用列表时提示渠道不可用', async () => {
    mockedFetchProjectChannels.mockResolvedValue([platformChannel])

    renderStart('/projects/start?channelAccountId=999')

    expect(await screen.findByText('渠道不可用')).toBeInTheDocument()
    expect(mockedCreateBlankProject).not.toHaveBeenCalled()
  })

  it('StrictMode 下只发起一次创建请求序列', async () => {
    renderStart('/projects/start?channelAccountId=1', true)

    await waitFor(() => expect(mockedCreateBlankProject).toHaveBeenCalledTimes(1))
    expect(mockedFetchProjectChannels).toHaveBeenCalledTimes(1)
  })
})

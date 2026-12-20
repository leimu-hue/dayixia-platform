import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/project', () => ({
  createBlankProject: vi.fn(),
  createZipProject: vi.fn(),
  createGithubProject: vi.fn(),
}))

import { ApiError } from '@/api/client'
import { createBlankProject, createGithubProject, createZipProject } from '@/api/project'
import { InitSource, InitStatus, type ProjectDetail } from '@/api/types/project'
import CreateProjectModal from '@/components/project/CreateProjectModal'

const detail: ProjectDetail = {
  id: 1,
  name: '新项目',
  description: '描述',
  initSource: InitSource.Blank,
  initStatus: InitStatus.Ready,
  sessionCount: 1,
  activeSessionId: 10,
  initErrorCode: 0,
  initError: '',
  createTime: '2026-12-14 10:00:00',
  updateTime: '2026-12-14 10:00:00',
}

function renderModal(onCreated = vi.fn(), onClose = vi.fn()) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <CreateProjectModal onClose={onClose} onCreated={onCreated} />
      </AntdApp>
    </QueryClientProvider>,
  )
  return { onCreated, onClose }
}

describe('CreateProjectModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('空白项目提交名称与描述，成功后提示并通知父级', async () => {
    vi.mocked(createBlankProject).mockResolvedValue(detail)
    const { onCreated } = renderModal()

    fireEvent.change(screen.getByLabelText('项目名称'), { target: { value: '新项目' } })
    fireEvent.change(screen.getByLabelText('项目描述'), { target: { value: '描述' } })
    fireEvent.click(screen.getByRole('button', { name: /创\s*建/ }))

    await waitFor(() =>
      expect(createBlankProject).toHaveBeenCalledWith({ name: '新项目', description: '描述' }),
    )
    expect(await screen.findByText('项目已创建')).toBeInTheDocument()
    expect(onCreated).toHaveBeenCalledWith(detail, InitSource.Blank)
  })

  it('上传压缩包未选文件时拦截提交', async () => {
    renderModal()

    fireEvent.click(screen.getByRole('tab', { name: '上传压缩包' }))
    fireEvent.click(screen.getByRole('button', { name: /创\s*建/ }))

    expect(await screen.findByText('请选择压缩包')).toBeInTheDocument()
    expect(createZipProject).not.toHaveBeenCalled()
  })

  it('GitHub 仓库校验地址格式并按仓库名派生默认项目名', async () => {
    vi.mocked(createGithubProject).mockResolvedValue({
      ...detail,
      name: 'demo',
      initSource: InitSource.Github,
    })
    const { onCreated } = renderModal()

    fireEvent.click(screen.getByRole('tab', { name: 'GitHub 仓库' }))
    const urlInput = screen.getByPlaceholderText('https://github.com/owner/repo')
    fireEvent.change(urlInput, { target: { value: 'http://github.com/owner/repo' } })
    fireEvent.click(screen.getByRole('button', { name: /创\s*建/ }))
    expect(await screen.findByText('仓库地址格式不正确')).toBeInTheDocument()
    expect(createGithubProject).not.toHaveBeenCalled()

    fireEvent.change(urlInput, { target: { value: 'https://github.com/dayixia/demo.git' } })
    fireEvent.click(screen.getByRole('button', { name: /创\s*建/ }))

    await waitFor(() =>
      expect(createGithubProject).toHaveBeenCalledWith({
        url: 'https://github.com/dayixia/demo.git',
        name: 'demo',
        description: '',
      }),
    )
    expect(await screen.findByText('项目已创建，正在导入初始内容')).toBeInTheDocument()
    expect(onCreated).toHaveBeenCalledWith(
      expect.objectContaining({ name: 'demo' }),
      InitSource.Github,
    )
  })

  it('接口失败时展示错误文案', async () => {
    vi.mocked(createBlankProject).mockRejectedValue(new ApiError(40910, '项目名称已存在'))
    renderModal()

    fireEvent.click(screen.getByRole('button', { name: /创\s*建/ }))

    expect(await screen.findByText('项目名称已存在')).toBeInTheDocument()
  })
})

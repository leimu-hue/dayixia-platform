import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/project', () => ({
  fetchProjectFiles: vi.fn(),
  fetchTextPreview: vi.fn(),
  projectRawFileUrl: vi.fn((projectId: number, path: string) => `/raw/${projectId}/${path}`),
}))

vi.mock('@/components/common/preview/FilePreview', () => ({
  default: ({ path, content }: { path: string; content: string }) => (
    <pre data-testid="file-preview">{`${path}:${content}`}</pre>
  ),
}))

import { ApiError } from '@/api/client'
import { fetchProjectFiles, fetchTextPreview, projectRawFileUrl } from '@/api/project'
import { FileNodeType, InitStatus, type FileNode } from '@/api/types/project'
import ProjectFilePanel from '@/components/project/ProjectFilePanel'

const mockedFetchFiles = vi.mocked(fetchProjectFiles)
const mockedFetchText = vi.mocked(fetchTextPreview)

function file(
  name: string,
  size: number,
  path = name,
  modifiedAt = '2026-12-14 10:00:00',
): FileNode {
  return { name, path, type: FileNodeType.File, size, modifiedAt }
}

function dir(name: string, path = name): FileNode {
  return { name, path, type: FileNodeType.Dir, size: 0, modifiedAt: '2026-12-14 10:00:00' }
}

function renderPanel(initStatus: InitStatus = InitStatus.Ready) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <ProjectFilePanel projectId={1} project={{ initStatus }} />
      </AntdApp>
    </QueryClientProvider>,
  )
}

describe('ProjectFilePanel', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(projectRawFileUrl).mockImplementation(
      (projectId: number, path: string) => `/raw/${projectId}/${path}`,
    )
  })

  it('导入中与导入失败时不请求目录并给出对应提示', () => {
    const importing = renderPanel(InitStatus.Importing)
    expect(screen.getByText('初始内容导入完成后可见')).toBeInTheDocument()
    importing.unmount()

    renderPanel(InitStatus.Failed)
    expect(screen.getByText('导入失败，暂无文件')).toBeInTheDocument()
    expect(mockedFetchFiles).not.toHaveBeenCalled()
  })

  it('目录为空时提示项目目录为空', async () => {
    mockedFetchFiles.mockResolvedValue([])
    renderPanel()

    expect(await screen.findByText('项目目录为空')).toBeInTheDocument()
    expect(screen.getByText('不提供上传、下载与删除')).toBeInTheDocument()
  })

  it('目录懒加载，点击文本文件展示预览与大小', async () => {
    mockedFetchFiles.mockImplementation(async (_projectId, path) => {
      if (!path) return [dir('src'), file('README.md', 1860)]
      if (path === 'src') return [file('main.ts', 1240, 'src/main.ts')]
      return []
    })
    mockedFetchText.mockResolvedValue({
      path: 'src/main.ts',
      content: 'console.log("ok")',
    })
    renderPanel()

    expect(await screen.findByText('README.md')).toBeInTheDocument()
    expect(mockedFetchFiles).toHaveBeenCalledTimes(1)

    fireEvent.click(screen.getByRole('button', { name: /src/ }))
    expect(await screen.findByText('main.ts')).toBeInTheDocument()
    expect(mockedFetchFiles).toHaveBeenCalledWith(1, 'src')

    fireEvent.click(screen.getByRole('button', { name: /main\.ts/ }))
    expect(await screen.findByTestId('file-preview')).toHaveTextContent(
      'src/main.ts:console.log("ok")',
    )
    expect(screen.getAllByText('1.2 KB')).toHaveLength(2)
    expect(screen.getByRole('button', { name: '关闭预览' })).toBeInTheDocument()
  })

  it('文本预览失败时展示接口错误文案并支持重试', async () => {
    mockedFetchFiles.mockResolvedValue([file('README.md', 1860)])
    mockedFetchText.mockRejectedValue(new ApiError(42243, '文件超过预览大小上限'))
    renderPanel()

    fireEvent.click(await screen.findByRole('button', { name: /README\.md/ }))

    expect(await screen.findByText('文件超过预览大小上限')).toBeInTheDocument()
    expect(screen.getByText('文本预览失败')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /重\s*试/ }))
    await waitFor(() => expect(mockedFetchText).toHaveBeenCalledTimes(2))
  })

  it('图片走原始文件地址，加载失败时提示；不支持的类型不请求预览', async () => {
    mockedFetchFiles.mockResolvedValue([
      file('logo.png', 18422),
      file('archive.zip', 100),
    ])
    renderPanel()

    fireEvent.click(await screen.findByRole('button', { name: /logo\.png/ }))
    const image = screen.getByRole('img', { name: 'logo.png' })
    expect(image).toHaveAttribute('src', '/raw/1/logo.png')
    expect(projectRawFileUrl).toHaveBeenCalledWith(1, 'logo.png')

    fireEvent.error(image)
    expect(screen.getByText('图片加载失败')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /archive\.zip/ }))
    expect(screen.getByText('文件不支持预览（42244）')).toBeInTheDocument()
    expect(mockedFetchText).not.toHaveBeenCalled()
  })

  it('切换图片后重置加载失败状态', async () => {
    mockedFetchFiles.mockResolvedValue([file('broken.png', 100), file('ok.png', 200)])
    renderPanel()

    fireEvent.click(await screen.findByRole('button', { name: /broken\.png/ }))
    const brokenImage = screen.getByRole('img', { name: 'broken.png' })
    fireEvent.error(brokenImage)
    expect(screen.getByText('图片加载失败')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /ok\.png/ }))
    expect(await screen.findByRole('img', { name: 'ok.png' })).toHaveAttribute('src', '/raw/1/ok.png')
  })

  it('刷新按钮失效文件缓存并提示', async () => {
    mockedFetchFiles.mockResolvedValue([file('README.md', 1860)])
    renderPanel()
    await screen.findByText('README.md')
    expect(mockedFetchFiles).toHaveBeenCalledTimes(1)

    fireEvent.click(screen.getByRole('button', { name: '刷新文件列表' }))

    expect(await screen.findByText('文件列表已刷新')).toBeInTheDocument()
    await waitFor(() => expect(mockedFetchFiles).toHaveBeenCalledTimes(2))
  })
})

import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/client')>()
  return { ...actual, request: vi.fn(async () => null) }
})

import { IMPORT_TIMEOUT_MS, request } from '@/api/client'
import {
  CHAT_TIMEOUT_MS,
  createBlankProject,
  createGithubProject,
  createSession,
  createZipProject,
  deleteProject,
  deleteSession,
  fetchAdminProject,
  fetchAdminProjects,
  fetchMessages,
  fetchProject,
  fetchProjectChannels,
  fetchProjectFiles,
  fetchProjects,
  fetchSessions,
  fetchTextPreview,
  projectRawFileUrl,
  renameSession,
  retryProjectInit,
  sendMessage,
  updateProject,
} from '@/api/project'

const mockedRequest = vi.mocked(request)

describe('项目接口', () => {
  it('我的项目分页查询只在有关键字时携带 keyword', async () => {
    mockedRequest.mockClear()

    await fetchProjects({ page: 1, size: 20 })
    await fetchProjects({ page: 2, size: 10, keyword: '渠道 说明' })

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/projects?page=1&size=20')
    expect(mockedRequest).toHaveBeenNthCalledWith(
      2,
      `/projects?page=2&size=10&${new URLSearchParams({ keyword: '渠道 说明' }).toString()}`,
    )
  })

  it('查询当前身份可用入口渠道', async () => {
    mockedRequest.mockClear()

    await fetchProjectChannels()

    expect(mockedRequest).toHaveBeenCalledWith('/projects/channels')
  })

  it('创建三种来源的项目走各自路径与超时', async () => {
    mockedRequest.mockClear()

    await createBlankProject({ name: '空白项目', description: '描述', channelAccountId: 1 })
    await createGithubProject({
      url: 'https://github.com/owner/repo',
      name: '仓库',
      description: '',
      channelAccountId: 1,
    })

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/projects', {
      method: 'POST',
      body: JSON.stringify({ name: '空白项目', description: '描述', channelAccountId: 1 }),
    })
    expect(mockedRequest).toHaveBeenNthCalledWith(
      2,
      '/projects/github',
      {
        method: 'POST',
        body: JSON.stringify({
          url: 'https://github.com/owner/repo',
          name: '仓库',
          description: '',
          channelAccountId: 1,
        }),
      },
      IMPORT_TIMEOUT_MS,
    )
  })

  it('上传压缩包使用 FormData 并放宽超时', async () => {
    mockedRequest.mockClear()
    const file = new File(['zip-content'], 'demo.zip', { type: 'application/zip' })

    await createZipProject(file, {
      name: '导入项目',
      description: '来自压缩包',
      channelAccountId: 1,
    })

    expect(mockedRequest).toHaveBeenCalledWith(
      '/projects/zip',
      expect.objectContaining({ method: 'POST' }),
      IMPORT_TIMEOUT_MS,
    )
    const body = mockedRequest.mock.calls[0]?.[1]?.body
    expect(body).toBeInstanceOf(FormData)
    if (!(body instanceof FormData)) throw new Error('期望 FormData 请求体')
    expect((body.get('file') as File).name).toBe('demo.zip')
    expect(body.get('name')).toBe('导入项目')
    expect(body.get('description')).toBe('来自压缩包')
    expect(body.get('channelAccountId')).toBe('1')
  })

  it('项目详情、修改、删除与重试导入使用对应方法与路径', async () => {
    mockedRequest.mockClear()

    await fetchProject(12)
    await updateProject(12, { name: '新名称' })
    await deleteProject(12)
    await retryProjectInit(12)

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/projects/12')
    expect(mockedRequest).toHaveBeenNthCalledWith(2, '/projects/12', {
      method: 'PUT',
      body: JSON.stringify({ name: '新名称' }),
    })
    expect(mockedRequest).toHaveBeenNthCalledWith(3, '/projects/12', { method: 'DELETE' })
    expect(mockedRequest).toHaveBeenNthCalledWith(4, '/projects/12/init/retry', {
      method: 'POST',
    })
  })
})

describe('会话与消息接口', () => {
  it('会话列表、新建、重命名与删除走对应路径', async () => {
    mockedRequest.mockClear()

    await fetchSessions(5)
    await createSession(5)
    await renameSession(5, 9, '新的标题')
    await deleteSession(5, 9)

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/projects/5/sessions')
    expect(mockedRequest).toHaveBeenNthCalledWith(2, '/projects/5/sessions', { method: 'POST' })
    expect(mockedRequest).toHaveBeenNthCalledWith(3, '/projects/5/sessions/9', {
      method: 'PUT',
      body: JSON.stringify({ title: '新的标题' }),
    })
    expect(mockedRequest).toHaveBeenNthCalledWith(4, '/projects/5/sessions/9', {
      method: 'DELETE',
    })
  })

  it('消息分页按游标拼参数，不传参时不带问号', async () => {
    mockedRequest.mockClear()

    await fetchMessages(5, 9)
    await fetchMessages(5, 9, { beforeId: 100, size: 50 })

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/projects/5/sessions/9/messages')
    expect(mockedRequest).toHaveBeenNthCalledWith(
      2,
      '/projects/5/sessions/9/messages?beforeId=100&size=50',
    )
  })

  it('发送消息使用 JSON 请求体与长超时', async () => {
    mockedRequest.mockClear()

    await sendMessage(5, 9, { content: '你好' })

    expect(CHAT_TIMEOUT_MS).toBe(180_000)
    expect(mockedRequest).toHaveBeenCalledWith(
      '/projects/5/sessions/9/messages',
      { method: 'POST', body: JSON.stringify({ content: '你好' }) },
      CHAT_TIMEOUT_MS,
    )
  })
})

describe('项目文件与管理端接口', () => {
  it('文件列表在路径为空时不携带 path，文本预览会编码路径', async () => {
    mockedRequest.mockClear()

    await fetchProjectFiles(3)
    await fetchProjectFiles(3, 'src/组件')
    await fetchTextPreview(3, 'src/组件/表格 patterns.md')

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/projects/3/files')
    expect(mockedRequest).toHaveBeenNthCalledWith(
      2,
      `/projects/3/files?${new URLSearchParams({ path: 'src/组件' }).toString()}`,
    )
    expect(mockedRequest).toHaveBeenNthCalledWith(
      3,
      `/projects/3/files/content?${new URLSearchParams({ path: 'src/组件/表格 patterns.md' }).toString()}`,
    )
  })

  it('图片原始地址带 /api 前缀并转义路径', () => {
    expect(projectRawFileUrl(3, 'assets/logo 1.png')).toBe(
      '/api/projects/3/files/raw?path=assets%2Flogo%201.png',
    )
  })

  it('管理端项目列表按条件携带关键字与属主用户 ID', async () => {
    mockedRequest.mockClear()

    await fetchAdminProjects({ page: 1, size: 10 })
    await fetchAdminProjects({ page: 2, size: 20, keyword: '渠道', ownerUserId: 7 })
    await fetchAdminProject(9)

    expect(mockedRequest).toHaveBeenNthCalledWith(1, '/admin/projects?page=1&size=10')
    expect(mockedRequest).toHaveBeenNthCalledWith(
      2,
      `/admin/projects?page=2&size=20&keyword=${encodeURIComponent('渠道')}&ownerUserId=7`,
    )
    expect(mockedRequest).toHaveBeenNthCalledWith(3, '/admin/projects/9')
  })
})

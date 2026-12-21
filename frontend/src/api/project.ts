import { IMPORT_TIMEOUT_MS, request } from '@/api/client'
import type {
  AdminProjectDetail,
  AdminProjectPageQuery,
  AdminProjectPageResult,
  FileNode,
  MessagePage,
  MessagePageQuery,
  MessageSendResult,
  ProjectChannelOption,
  ProjectCreatePayload,
  ProjectDetail,
  ProjectGithubPayload,
  ProjectPageQuery,
  ProjectPageResult,
  ProjectSession,
  ProjectUpdatePayload,
  SendMessagePayload,
  SessionDeleteResult,
  TextPreview,
} from '@/api/types/project'

/** 发送消息超时：同步完成一轮对话，接口要求不小于 120 秒 */
export const CHAT_TIMEOUT_MS = 180_000

function projectPath(projectId: number): string {
  return `/projects/${projectId}`
}

/** 查询当前身份可用入口渠道 */
export function fetchProjectChannels(): Promise<ProjectChannelOption[]> {
  return request<ProjectChannelOption[]>('/projects/channels')
}

/** 分页查询我的项目（2.1） */
export function fetchProjects(params: ProjectPageQuery): Promise<ProjectPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.keyword) query.set('keyword', params.keyword)
  return request<ProjectPageResult>(`/projects?${query.toString()}`)
}

/** 创建空白项目（2.2） */
export function createBlankProject(payload: ProjectCreatePayload): Promise<ProjectDetail> {
  return request<ProjectDetail>('/projects', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 上传压缩包创建项目（2.3）：长超时覆盖上传与校验 */
export function createZipProject(
  file: File,
  payload: ProjectCreatePayload,
): Promise<ProjectDetail> {
  const form = new FormData()
  form.append('file', file)
  if (payload.name) form.append('name', payload.name)
  if (payload.description) form.append('description', payload.description)
  form.append('channelAccountId', String(payload.channelAccountId))
  return request<ProjectDetail>(
    '/projects/zip',
    { method: 'POST', body: form },
    IMPORT_TIMEOUT_MS,
  )
}

/** 用 GitHub 公开仓库创建项目（2.4）：长超时覆盖远程校验与拉取准备 */
export function createGithubProject(payload: ProjectGithubPayload): Promise<ProjectDetail> {
  return request<ProjectDetail>(
    '/projects/github',
    { method: 'POST', body: JSON.stringify(payload) },
    IMPORT_TIMEOUT_MS,
  )
}

/** 查询项目详情（2.5） */
export function fetchProject(projectId: number): Promise<ProjectDetail> {
  return request<ProjectDetail>(projectPath(projectId))
}

/** 修改项目（2.6）：不传 description 保持原描述不变 */
export function updateProject(
  projectId: number,
  payload: ProjectUpdatePayload,
): Promise<ProjectDetail> {
  return request<ProjectDetail>(projectPath(projectId), {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 删除项目（2.7） */
export function deleteProject(projectId: number): Promise<null> {
  return request<null>(projectPath(projectId), { method: 'DELETE' })
}

/** 重试项目初始内容导入（2.8） */
export function retryProjectInit(projectId: number): Promise<ProjectDetail> {
  return request<ProjectDetail>(`${projectPath(projectId)}/init/retry`, { method: 'POST' })
}

/** 查询项目会话列表（2.9） */
export function fetchSessions(projectId: number): Promise<ProjectSession[]> {
  return request<ProjectSession[]>(`${projectPath(projectId)}/sessions`)
}

/** 新建会话（2.10） */
export function createSession(projectId: number): Promise<ProjectSession> {
  return request<ProjectSession>(`${projectPath(projectId)}/sessions`, { method: 'POST' })
}

/** 重命名会话（2.11） */
export function renameSession(
  projectId: number,
  sessionId: number,
  title: string,
): Promise<ProjectSession> {
  return request<ProjectSession>(`${projectPath(projectId)}/sessions/${sessionId}`, {
    method: 'PUT',
    body: JSON.stringify({ title }),
  })
}

/** 删除会话（2.12） */
export function deleteSession(
  projectId: number,
  sessionId: number,
): Promise<SessionDeleteResult> {
  return request<SessionDeleteResult>(`${projectPath(projectId)}/sessions/${sessionId}`, {
    method: 'DELETE',
  })
}

/** 游标分页查询会话消息（2.13） */
export function fetchMessages(
  projectId: number,
  sessionId: number,
  params: MessagePageQuery = {},
): Promise<MessagePage> {
  const query = new URLSearchParams()
  if (params.beforeId !== undefined) query.set('beforeId', String(params.beforeId))
  if (params.size !== undefined) query.set('size', String(params.size))
  const suffix = query.toString()
  return request<MessagePage>(
    `${projectPath(projectId)}/sessions/${sessionId}/messages${suffix ? `?${suffix}` : ''}`,
  )
}

/** 发送消息并同步完成一轮对话（2.14） */
export function sendMessage(
  projectId: number,
  sessionId: number,
  payload: SendMessagePayload,
): Promise<MessageSendResult> {
  return request<MessageSendResult>(
    `${projectPath(projectId)}/sessions/${sessionId}/messages`,
    {
      method: 'POST',
      body: JSON.stringify(payload),
    },
    CHAT_TIMEOUT_MS,
  )
}

/** 只读查询项目目录下一级子项（2.15） */
export function fetchProjectFiles(projectId: number, path = ''): Promise<FileNode[]> {
  const query = new URLSearchParams()
  if (path) query.set('path', path)
  const suffix = query.toString()
  return request<FileNode[]>(
    `${projectPath(projectId)}/files${suffix ? `?${suffix}` : ''}`,
  )
}

/** 只读预览项目文本文件（2.16） */
export function fetchTextPreview(projectId: number, path: string): Promise<TextPreview> {
  const query = new URLSearchParams()
  query.set('path', path)
  return request<TextPreview>(`${projectPath(projectId)}/files/content?${query.toString()}`)
}

/** 项目图片文件地址（2.17）：二进制流直接交给 <img>，经同源 Cookie 鉴权 */
export function projectRawFileUrl(projectId: number, path: string): string {
  return `/api${projectPath(projectId)}/files/raw?path=${encodeURIComponent(path)}`
}

/** 管理端分页查询项目（2.18） */
export function fetchAdminProjects(
  params: AdminProjectPageQuery,
): Promise<AdminProjectPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.keyword) query.set('keyword', params.keyword)
  if (params.ownerUserId !== undefined) query.set('ownerUserId', String(params.ownerUserId))
  return request<AdminProjectPageResult>(`/admin/projects?${query.toString()}`)
}

/** 管理端查询项目详情（2.19） */
export function fetchAdminProject(projectId: number): Promise<AdminProjectDetail> {
  return request<AdminProjectDetail>(`/admin/projects/${projectId}`)
}

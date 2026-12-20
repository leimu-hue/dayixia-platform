import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/project', () => ({
  fetchProject: vi.fn(),
  fetchSessions: vi.fn(),
  fetchMessages: vi.fn(),
  sendMessage: vi.fn(),
  createSession: vi.fn(),
  renameSession: vi.fn(),
  deleteSession: vi.fn(),
  updateProject: vi.fn(),
  deleteProject: vi.fn(),
  retryProjectInit: vi.fn(),
  fetchProjectFiles: vi.fn(),
  fetchTextPreview: vi.fn(),
  projectRawFileUrl: vi.fn(),
}))

vi.mock('@/components/common/preview/FilePreview', () => ({
  default: ({ path, content }: { path: string; content: string }) => (
    <pre data-testid="file-preview">{`${path}:${content}`}</pre>
  ),
}))

// 测试环境不驱动 Slate 富文本编辑器，用等价受控 textarea 验证输入区的状态与发送契约
vi.mock('@ant-design/agentic-ui/dist/MarkdownInputField/MarkdownInputField.js', () => ({
  MarkdownInputField: (props: {
    value?: string
    onChange?: (value: string) => void
    onSend?: (value: string) => Promise<void>
    placeholder?: string
    disabled?: boolean
    allowEmptySubmit?: boolean
    sendButtonProps?: { disabled?: boolean }
  }) => {
    const value = props.value ?? ''
    const disabled = Boolean(props.disabled || props.sendButtonProps?.disabled)
    const triggerSend = () => {
      if (disabled) return
      if (!props.allowEmptySubmit && !value.trim()) return
      void Promise.resolve(props.onSend?.(value)).then(() => props.onChange?.(''))
    }
    return (
      <div>
        <textarea
          aria-label="消息内容"
          placeholder={props.placeholder}
          value={value}
          disabled={disabled}
          onChange={(event) => props.onChange?.(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter' && !event.shiftKey) {
              event.preventDefault()
              triggerSend()
            }
          }}
        />
        <button type="button" aria-label="发送消息" disabled={disabled} onClick={triggerSend}>
          发送
        </button>
      </div>
    )
  },
}))

import { ApiError } from '@/api/client'
import {
  createSession,
  deleteProject,
  deleteSession,
  fetchMessages,
  fetchProject,
  fetchProjectFiles,
  fetchSessions,
  fetchTextPreview,
  projectRawFileUrl,
  renameSession,
  retryProjectInit,
  sendMessage,
  updateProject,
} from '@/api/project'
import {
  FileNodeType,
  InitSource,
  InitStatus,
  MessageStatus,
  MessageType,
  SessionStatus,
  type MessageSendResult,
  type MessageVO,
  type ProjectDetail,
  type ProjectSession,
} from '@/api/types/project'
import ProjectWorkbenchPage from '@/pages/projects/ProjectWorkbenchPage'

const mockedFetchProject = vi.mocked(fetchProject)
const mockedFetchSessions = vi.mocked(fetchSessions)
const mockedFetchMessages = vi.mocked(fetchMessages)
const mockedSendMessage = vi.mocked(sendMessage)
const mockedCreateSession = vi.mocked(createSession)
const mockedRenameSession = vi.mocked(renameSession)
const mockedDeleteSession = vi.mocked(deleteSession)
const mockedUpdateProject = vi.mocked(updateProject)
const mockedDeleteProject = vi.mocked(deleteProject)
const mockedRetryProjectInit = vi.mocked(retryProjectInit)
const mockedFetchProjectFiles = vi.mocked(fetchProjectFiles)
const mockedFetchTextPreview = vi.mocked(fetchTextPreview)
const mockedProjectRawFileUrl = vi.mocked(projectRawFileUrl)

const readyProject: ProjectDetail = {
  id: 1,
  name: '渠道接入说明',
  description: '整理新渠道接入的前置条件与联调清单',
  initSource: InitSource.Github,
  initStatus: InitStatus.Ready,
  sessionCount: 2,
  activeSessionId: 101,
  initErrorCode: 0,
  initError: '',
  createTime: '2026-12-14 09:00:00',
  updateTime: '2026-12-14 10:31:00',
}

const activeSession: ProjectSession = {
  id: 101,
  title: '仓库结构梳理',
  status: SessionStatus.Active,
  lastMessageAt: '2026-12-14 10:31:00',
  createTime: '2026-12-14 09:00:00',
  updateTime: '2026-12-14 10:31:00',
}

const historySession: ProjectSession = {
  id: 102,
  title: '依赖升级评估',
  status: SessionStatus.History,
  lastMessageAt: '2026-12-12 16:40:00',
  createTime: '2026-12-11 09:00:00',
  updateTime: '2026-12-12 16:40:00',
}

function message(overrides: Partial<MessageVO> = {}): MessageVO {
  return {
    id: 1,
    type: MessageType.ModelOutput,
    noticeType: '',
    noticeData: {},
    content: '',
    status: MessageStatus.Success,
    toolName: '',
    toolCalls: [],
    agentName: '',
    modelName: '',
    tokenCount: 0,
    errorCode: 0,
    errorMessage: '',
    skillId: 0,
    skillName: '',
    skillVersionId: 0,
    skillRevision: 0,
    truncated: false,
    createTime: '2026-12-14 09:58:00',
    ...overrides,
  }
}

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}</div>
}

function renderWorkbench(
  initialEntry: string | { pathname: string; state?: { initialPrompt?: string } } = '/projects/1',
) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MemoryRouter initialEntries={[initialEntry]}>
          <Routes>
            <Route path="/projects" element={<LocationProbe />} />
            <Route path="/projects/:id" element={<ProjectWorkbenchPage />} />
          </Routes>
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>,
  )
}

function openPanel(name: '会话' | '文件') {
  fireEvent.click(screen.getByRole('button', { name: `展开${name}` }))
}

function byTitle(title: string): HTMLElement {
  const [element] = screen.getAllByTitle(title)
  if (!element) throw new Error(`未找到标题：${title}`)
  return element
}

async function waitForTitle(title: string): Promise<HTMLElement> {
  return waitFor(() => {
    const elements = screen.getAllByTitle(title)
    const [element] = elements
    if (!element) throw new Error(`未找到标题：${title}`)
    return element
  })
}

function projectHeading(name: string) {
  return screen.findByRole('heading', { level: 1, name: new RegExp(name) })
}

function confirmDialog(text: string): HTMLElement {
  const node = screen.getByText(text)
  const root = node.closest('.ant-modal-confirm')
  if (!(root instanceof HTMLElement)) throw new Error('未找到确认弹窗')
  return root
}

describe('ProjectWorkbenchPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchProject.mockResolvedValue(readyProject)
    mockedFetchSessions.mockResolvedValue([activeSession, historySession])
    mockedFetchMessages.mockResolvedValue({ list: [], hasMore: false, nextBeforeId: null })
    mockedFetchProjectFiles.mockResolvedValue([])
    mockedFetchTextPreview.mockResolvedValue({
      path: 'README.md',
      content: '# 渠道接入说明',
      truncated: false,
    })
    mockedProjectRawFileUrl.mockImplementation(
      (projectId: number, path: string) => `/api/projects/${projectId}/files/raw?path=${path}`,
    )
  })

  it('渲染项目头部、会话分组、消息回放与文件预览', async () => {
    mockedFetchMessages.mockResolvedValue({
      list: [
        message({ id: 1, type: MessageType.UserInput, content: '先看下仓库结构' }),
        message({
          id: 2,
          type: MessageType.ToolResult,
          toolName: 'list_dir',
          content: 'src/\n  main.ts',
          truncated: true,
        }),
        message({
          id: 3,
          content: 'src 下分四块',
          agentName: '通用助手',
          modelName: 'gpt-4.1-mini',
          toolCalls: [{ id: 'c1', name: 'read_file', arguments: '{}' }],
          tokenCount: 268,
          createTime: '2026-12-14 09:59:00',
        }),
      ],
      hasMore: false,
      nextBeforeId: null,
    })
    mockedFetchProjectFiles.mockResolvedValue([
      {
        name: 'README.md',
        path: 'README.md',
        type: FileNodeType.File,
        size: 1860,
        modifiedAt: '2026-12-14 09:00:00',
      },
    ])
    renderWorkbench()

    expect(
      await projectHeading('渠道接入说明'),
    ).toBeInTheDocument()
    expect(screen.getByText('就绪')).toBeInTheDocument()
    openPanel('会话')
    openPanel('文件')
    await waitForTitle('仓库结构梳理')
    expect(await screen.findByText('先看下仓库结构')).toBeInTheDocument()
    expect(await screen.findByText('src 下分四块')).toBeInTheDocument()
    expect(
      screen.getByText('通用助手 · gpt-4.1-mini · 工具 read_file · 268 tokens · 09:59'),
    ).toBeInTheDocument()
    expect(screen.getByText('执行者：通用助手 · 由渠道绑定决定')).toBeInTheDocument()
    expect(screen.queryByText('执行者由渠道绑定决定')).toBeNull()
    expect(mockedFetchMessages).toHaveBeenCalledWith(1, 101, { size: 50 })

    const toolChip = screen.getByRole('button', { name: /调用了 list_dir · 查看结果/ })
    fireEvent.click(toolChip)
    expect(screen.getByText(/src\//)).toBeInTheDocument()
    expect(screen.getByText(/回放时截断至 16KB/)).toBeInTheDocument()

    const readmeButton = await screen.findByRole('button', { name: /README\.md/ })
    fireEvent.click(readmeButton)
    expect(await screen.findByTestId('file-preview')).toHaveTextContent(
      'README.md:# 渠道接入说明',
    )
    expect(mockedFetchTextPreview).toHaveBeenCalledWith(1, 'README.md')
    expect(mockedFetchProjectFiles).toHaveBeenCalledWith(1, '')
    expect(screen.getByText('不提供上传、下载与删除')).toBeInTheDocument()
  })

  it('切换历史会话后展示只读提示并禁用输入', async () => {
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitFor(() => expect(mockedFetchMessages).toHaveBeenCalledWith(1, 101, { size: 50 }))

    fireEvent.click(byTitle('依赖升级评估'))

    await waitFor(() => expect(mockedFetchMessages).toHaveBeenCalledWith(1, 102, { size: 50 }))
    expect(await screen.findByText('历史会话只读：不能继续对话，可以重命名或删除。')).toBeInTheDocument()
    expect(screen.getByLabelText('消息内容')).toBeDisabled()
    expect(
      screen.getByText(
        '项目文件已就绪。给智能体发第一条消息开始，或从顶部打开「文件」查看项目文件。',
      ),
    ).toBeInTheDocument()
    expect(screen.getAllByText('依赖升级评估').length).toBeGreaterThan(0)
  })

  it('发送消息时显示乐观气泡与生成中，成功后追加本轮消息', async () => {
    mockedFetchMessages.mockResolvedValue({ list: [], hasMore: false, nextBeforeId: null })
    let resolveSend: (value: MessageSendResult) => void = () => undefined
    mockedSendMessage.mockReturnValue(
      new Promise<MessageSendResult>((resolve) => {
        resolveSend = resolve
      }),
    )
    renderWorkbench()
    await projectHeading('渠道接入说明')
    await waitForTitle('仓库结构梳理')

    const input = screen.getByLabelText('消息内容')
    expect(input).toBeEnabled()
    fireEvent.change(input, { target: { value: '顺便把日期工具改成 dayjs' } })
    fireEvent.click(screen.getByRole('button', { name: /发\s*送/ }))

    await waitFor(() =>
      expect(mockedSendMessage).toHaveBeenCalledWith(1, 101, {
        content: '顺便把日期工具改成 dayjs',
      }),
    )
    expect(screen.getAllByText('顺便把日期工具改成 dayjs').length).toBeGreaterThan(0)
    expect(screen.getByText('你 · 发送中')).toBeInTheDocument()
    expect(screen.getByText('正在生成')).toBeInTheDocument()
    expect(input).toBeDisabled()

    await act(async () => {
      resolveSend({
        messages: [
          message({
            id: 10,
            type: MessageType.UserInput,
            content: '顺便把日期工具改成 dayjs',
            createTime: '2026-12-14 10:31:00',
          }),
          message({
            id: 11,
            content: '好的，已调整。',
            agentName: '通用助手',
            createTime: '2026-12-14 10:31:05',
          }),
        ],
      })
    })

    expect(await screen.findByText('好的，已调整。')).toBeInTheDocument()
    expect(screen.getByText('你 · 10:31')).toBeInTheDocument()
    expect(screen.queryByText('你 · 发送中')).toBeNull()
  })

  it('发送失败时提示接口错误并重新加载保留的失败轮次', async () => {
    mockedFetchMessages
      .mockResolvedValueOnce({ list: [], hasMore: false, nextBeforeId: null })
      .mockResolvedValue({
        list: [
          message({
            id: 20,
            type: MessageType.UserInput,
            content: '继续改',
          }),
          message({
            id: 21,
            type: MessageType.PlatformNotice,
            noticeType: 'CHAT_FAILED',
            status: MessageStatus.Failed,
            errorCode: 50203,
            errorMessage: '对话生成失败',
          }),
        ],
        hasMore: false,
        nextBeforeId: null,
      })
    mockedSendMessage.mockRejectedValue(new ApiError(50203, '对话生成失败'))
    renderWorkbench()
    await projectHeading('渠道接入说明')
    await waitForTitle('仓库结构梳理')

    const input = screen.getByLabelText('消息内容')
    expect(input).toBeEnabled()
    fireEvent.change(input, { target: { value: '继续改' } })
    fireEvent.keyDown(input, { key: 'Enter' })

    await waitFor(() => expect(mockedSendMessage).toHaveBeenCalledTimes(1))
    expect((await screen.findAllByText(/对话生成失败/)).length).toBeGreaterThan(0)
    expect((await screen.findAllByText(/生成失败/)).length).toBeGreaterThan(0)
    await waitFor(() => expect(mockedFetchMessages).toHaveBeenCalledTimes(2))
  })

  it('空内容与超长消息分别拦截并提示', async () => {
    renderWorkbench()
    await projectHeading('渠道接入说明')
    await waitForTitle('仓库结构梳理')

    const input = screen.getByLabelText('消息内容')
    expect(input).toBeEnabled()
    fireEvent.change(input, { target: { value: '   ' } })
    fireEvent.click(screen.getByRole('button', { name: /发\s*送/ }))
    expect(await screen.findByText('请输入消息内容')).toBeInTheDocument()

    fireEvent.change(input, { target: { value: '啊'.repeat(11_000) } })
    fireEvent.click(screen.getByRole('button', { name: /发\s*送/ }))
    expect(await screen.findByText('消息内容超过长度限制')).toBeInTheDocument()
    expect(mockedSendMessage).not.toHaveBeenCalled()
  })

  it('新建会话成功后切换选中并提示原会话转历史', async () => {
    const newSession: ProjectSession = {
      id: 103,
      title: '新会话',
      status: SessionStatus.Active,
      lastMessageAt: null,
      createTime: '2026-12-14 11:00:00',
      updateTime: '2026-12-14 11:00:00',
    }
    mockedFetchSessions
      .mockResolvedValueOnce([activeSession, historySession])
      .mockResolvedValue([
        newSession,
        { ...activeSession, status: SessionStatus.History },
        historySession,
      ])
    mockedCreateSession.mockResolvedValue(newSession)
    renderWorkbench()

    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('仓库结构梳理')
    fireEvent.click(screen.getByRole('button', { name: /新\s*建/ }))

    await waitFor(() => expect(mockedCreateSession).toHaveBeenCalledWith(1))
    expect(await screen.findByText('已新建会话，原会话转为历史（只读）')).toBeInTheDocument()
    await waitFor(() =>
      expect(mockedFetchMessages).toHaveBeenCalledWith(1, 103, { size: 50 }),
    )
  })

  it('当前有效会话为空时复用而不调用新建接口', async () => {
    mockedFetchSessions.mockResolvedValue([
      { ...activeSession, lastMessageAt: null },
      historySession,
    ])
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('仓库结构梳理')

    fireEvent.click(screen.getByRole('button', { name: /新\s*建/ }))

    expect(await screen.findByText('当前已是空会话，直接复用')).toBeInTheDocument()
    expect(mockedCreateSession).not.toHaveBeenCalled()
  })

  it('初始内容未就绪时不能新建会话', async () => {
    mockedFetchProject.mockResolvedValue({
      ...readyProject,
      initStatus: InitStatus.Importing,
      initSource: InitSource.Zip,
    })
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('仓库结构梳理')

    fireEvent.click(screen.getByRole('button', { name: /新\s*建/ }))

    expect(await screen.findByText('初始内容未就绪，暂不能新建会话')).toBeInTheDocument()
    expect(mockedCreateSession).not.toHaveBeenCalled()
  })

  it('会话数量达到上限时拦截新建', async () => {
    const manySessions: ProjectSession[] = Array.from({ length: 50 }, (_, index) => ({
      ...historySession,
      id: 200 + index,
      title: `历史会话 ${index + 1}`,
      status: index === 0 ? SessionStatus.Active : SessionStatus.History,
    }))
    mockedFetchSessions.mockResolvedValue(manySessions)
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('历史会话 1')

    fireEvent.click(screen.getByRole('button', { name: /新\s*建/ }))

    expect(await screen.findByText('会话数量已达上限（50）')).toBeInTheDocument()
    expect(mockedCreateSession).not.toHaveBeenCalled()
  })

  it('删除当前有效会话后提示并切换到新建的空会话', async () => {
    mockedFetchSessions
      .mockResolvedValueOnce([activeSession, historySession])
      .mockResolvedValue([
        {
          id: 103,
          title: '新会话',
          status: SessionStatus.Active,
          lastMessageAt: null,
          createTime: '2026-12-14 11:00:00',
          updateTime: '2026-12-14 11:00:00',
        },
        historySession,
      ])
    mockedDeleteSession.mockResolvedValue({ activeSessionId: 103 })
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('仓库结构梳理')

    fireEvent.click(screen.getAllByRole('button', { name: '删除会话' })[0]!)
    const dialog = confirmDialog(
      '删除当前有效会话后，会自动新建一个空会话；历史消息不再可访问。',
    )
    fireEvent.click(within(dialog).getByRole('button', { name: /删\s*除/ }))

    await waitFor(() => expect(mockedDeleteSession).toHaveBeenCalledWith(1, 101))
    expect(await screen.findByText('已删除并新建空会话')).toBeInTheDocument()
    await waitFor(() => expect(mockedFetchMessages).toHaveBeenCalledWith(1, 103, { size: 50 }))
  })

  it('删除历史会话时使用不同确认文案并提示已删除', async () => {
    mockedDeleteSession.mockResolvedValue({ activeSessionId: 101 })
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('依赖升级评估')

    fireEvent.click(screen.getAllByRole('button', { name: '删除会话' })[1]!)
    const dialog = confirmDialog('删除后该历史会话不再显示，消息记录不会逐条清理。')
    fireEvent.click(within(dialog).getByRole('button', { name: /删\s*除/ }))

    await waitFor(() => expect(mockedDeleteSession).toHaveBeenCalledWith(1, 102))
    expect(await screen.findByText('会话已删除')).toBeInTheDocument()
  })

  it('重命名项目与会话分别调用对应接口并提示', async () => {
    mockedFetchSessions
      .mockResolvedValueOnce([activeSession, historySession])
      .mockResolvedValue([
        { ...activeSession, title: '新的会话标题' },
        historySession,
      ])
    mockedUpdateProject.mockResolvedValue({ ...readyProject, name: '新的项目名' })
    mockedRenameSession.mockResolvedValue({ ...activeSession, title: '新的会话标题' })
    renderWorkbench()
    await projectHeading('渠道接入说明')
    openPanel('会话')
    await waitForTitle('仓库结构梳理')

    fireEvent.click(screen.getByRole('button', { name: '重命名' }))
    fireEvent.change(screen.getByLabelText('项目名称（1–64 字）'), {
      target: { value: '新的项目名' },
    })
    fireEvent.click(screen.getByRole('button', { name: /保\s*存/ }))

    await waitFor(() => expect(mockedUpdateProject).toHaveBeenCalledWith(1, { name: '新的项目名' }))
    expect(await projectHeading('新的项目名')).toBeInTheDocument()

    fireEvent.click(screen.getAllByRole('button', { name: '重命名会话' })[0]!)
    fireEvent.change(screen.getByLabelText('会话标题（1–100 字）'), {
      target: { value: '新的会话标题' },
    })
    fireEvent.click(screen.getByRole('button', { name: /保\s*存/ }))

    await waitFor(() => expect(mockedRenameSession).toHaveBeenCalledWith(1, 101, '新的会话标题'))
    await waitFor(() => expect(byTitle('新的会话标题')).toBeInTheDocument())
  })

  it('确认删除项目后跳回项目列表并提示', async () => {
    mockedDeleteProject.mockResolvedValue(null)
    renderWorkbench()
    await projectHeading('渠道接入说明')

    fireEvent.click(screen.getByRole('button', { name: /^删\s*除$/ }))
    const dialog = confirmDialog(
      '删除后项目文件将一并清理，该操作不可恢复。会话与消息记录也会随之关闭。',
    )
    fireEvent.click(within(dialog).getByRole('button', { name: /删\s*除/ }))

    await waitFor(() => expect(mockedDeleteProject).toHaveBeenCalledWith(1))
    expect(await screen.findByText('项目已删除，文件将在后台清理')).toBeInTheDocument()
    expect(await screen.findByTestId('location')).toHaveTextContent('/projects')
  })

  it('导入中展示状态条与来源说明，导入失败可重试', async () => {
    mockedFetchProject.mockResolvedValueOnce({
      ...readyProject,
      initStatus: InitStatus.Importing,
      initSource: InitSource.Zip,
    })
    const importing = renderWorkbench()
    expect(
      await screen.findByText('正在导入初始内容：解压并校验压缩包，完成后才能发送消息'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('导入进度')).toBeInTheDocument()
    expect(screen.getByLabelText('消息内容')).toBeDisabled()
    importing.unmount()

    mockedFetchProject.mockResolvedValue({
      ...readyProject,
      initStatus: InitStatus.Failed,
      initErrorCode: 50202,
      initError: '初始内容导入失败',
    })
    mockedRetryProjectInit.mockResolvedValue({
      ...readyProject,
      initStatus: InitStatus.Importing,
      initSource: InitSource.Github,
    })
    renderWorkbench()
    expect(
      await screen.findByText('初始内容导入失败（50202）：已保留来源文件，重试无需重新上传'),
    ).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /重试导入/ }))

    await waitFor(() => expect(mockedRetryProjectInit).toHaveBeenCalledWith(1))
    expect(await screen.findByText('已重新提交导入')).toBeInTheDocument()
    expect(
      await screen.findByText('正在导入初始内容：拉取仓库 zipball，完成后才能发送消息'),
    ).toBeInTheDocument()
  })

  it('会话栏与文件树默认收起，可通过边缘把手展开、收起与键盘调宽', async () => {
    renderWorkbench()
    await projectHeading('渠道接入说明')

    expect(screen.getByRole('button', { name: '展开会话' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '展开文件' })).toBeInTheDocument()
    expect(screen.queryByText('同一项目同时只有一个进行中的会话')).toBeNull()
    expect(screen.queryByText('不提供上传、下载与删除')).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: '展开会话' }))
    expect(screen.getByText('同一项目同时只有一个进行中的会话')).toBeInTheDocument()
    const sessionsSeparator = screen.getByRole('separator', { name: '调整会话栏宽度' })
    expect(sessionsSeparator).toHaveAttribute('aria-valuenow', '240')
    fireEvent.keyDown(sessionsSeparator, { key: 'ArrowRight' })
    expect(sessionsSeparator).toHaveAttribute('aria-valuenow', '256')

    fireEvent.click(screen.getByRole('button', { name: '收起会话' }))
    expect(screen.queryByText('同一项目同时只有一个进行中的会话')).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: '展开文件' }))
    expect(await screen.findByText('不提供上传、下载与删除')).toBeInTheDocument()
    expect(screen.getByRole('separator', { name: '调整文件栏宽度' })).toBeInTheDocument()
    await waitFor(() => expect(mockedFetchProjectFiles).toHaveBeenCalledWith(1, ''))
    fireEvent.click(screen.getByRole('button', { name: '收起文件' }))
    expect(screen.queryByText('不提供上传、下载与删除')).toBeNull()
  })

  it('移动端使用底部抽屉展开会话与文件，重命名和删除收进更多菜单', async () => {
    vi.spyOn(window, 'matchMedia').mockImplementation(
      (query: string) =>
        ({
          matches: query === '(max-width: 899.98px)',
          media: query,
          onchange: null,
          addEventListener: () => undefined,
          removeEventListener: () => undefined,
          addListener: () => undefined,
          removeListener: () => undefined,
          dispatchEvent: () => false,
        }) as MediaQueryList,
    )
    const { container } = renderWorkbench()
    await projectHeading('渠道接入说明')

    expect(container.querySelector('[data-layout="compact"]')).not.toBeNull()
    expect(screen.queryByRole('button', { name: '重命名' })).toBeNull()
    expect(screen.queryByRole('button', { name: '删除' })).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: '更多操作' }))
    expect(await screen.findByText('重命名')).toBeInTheDocument()
    expect(screen.getByText('删除')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: '展开会话' }))
    const sessionsDrawer = await screen.findByRole('dialog', { name: '会话面板' })
    expect(within(sessionsDrawer).getByText('同一项目同时只有一个进行中的会话')).toBeInTheDocument()
    expect(screen.getByLabelText('消息内容')).toBeInTheDocument()
    fireEvent.click(within(sessionsDrawer).getByRole('button', { name: '收起会话' }))
    expect(screen.queryByRole('dialog', { name: '会话面板' })).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: '展开文件' }))
    const filesDrawer = await screen.findByRole('dialog', { name: '项目文件面板' })
    expect(within(filesDrawer).getByText('不提供上传、下载与删除')).toBeInTheDocument()
    await waitFor(() => expect(mockedFetchProjectFiles).toHaveBeenCalledWith(1, ''))
    fireEvent.click(within(filesDrawer).getByRole('button', { name: '收起文件' }))
    expect(screen.queryByRole('dialog', { name: '项目文件面板' })).toBeNull()
  })

  it('从首页快捷创建进入时自动发送首条提示词一次', async () => {
    const newProject: ProjectDetail = {
      ...readyProject,
      id: 9,
      name: '做一个记账工具',
      initSource: InitSource.Blank,
      sessionCount: 1,
      activeSessionId: 103,
    }
    const newSession: ProjectSession = {
      id: 103,
      title: '新会话',
      status: SessionStatus.Active,
      lastMessageAt: null,
      createTime: '2026-12-14 11:00:00',
      updateTime: '2026-12-14 11:00:00',
    }
    mockedFetchProject.mockResolvedValue(newProject)
    mockedFetchSessions.mockResolvedValue([newSession])
    mockedSendMessage.mockResolvedValue({
      messages: [
        message({ id: 30, type: MessageType.UserInput, content: '做一个记账工具' }),
        message({ id: 31, content: '好的，先帮你搭一个记账页面。' }),
      ],
    })

    renderWorkbench({
      pathname: '/projects/9',
      state: { initialPrompt: '做一个记账工具' },
    })

    await projectHeading('做一个记账工具')
    await waitFor(() =>
      expect(mockedSendMessage).toHaveBeenCalledWith(9, 103, { content: '做一个记账工具' }),
    )
    expect(await screen.findByText('好的，先帮你搭一个记账页面。')).toBeInTheDocument()
    expect(mockedSendMessage).toHaveBeenCalledTimes(1)
  })

  it('非法项目 ID 重定向到项目列表', async () => {
    renderWorkbench('/projects/abc')

    expect(await screen.findByTestId('location')).toHaveTextContent('/projects')
    expect(mockedFetchProject).not.toHaveBeenCalled()
  })

  it('项目详情加载失败时展示错误与返回入口', async () => {
    mockedFetchProject.mockRejectedValue(new ApiError(40410, '项目不存在'))
    renderWorkbench()

    expect(await screen.findByText('项目加载失败')).toBeInTheDocument()
    expect(screen.getByText('项目不存在')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /返回项目列表/ }))

    expect(await screen.findByTestId('location')).toHaveTextContent('/projects')
  })
})

import {
  ArrowLeftOutlined,
  CloseOutlined,
  DeleteOutlined,
  EditOutlined,
  EllipsisOutlined,
  FolderOutlined,
  LeftOutlined,
  RightOutlined,
  UnorderedListOutlined,
  WarningOutlined,
} from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Dropdown, Progress, Space, Spin, Tooltip, type MenuProps } from 'antd'
import {
  useEffect,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type PointerEvent as ReactPointerEvent,
} from 'react'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { PROJECT_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import {
  createSession,
  deleteProject,
  deleteSession,
  fetchProject,
  fetchSessions,
  renameSession,
  retryProjectInit,
  updateProject,
} from '@/api/project'
import {
  InitSource,
  InitStatus,
  SessionStatus,
  type ProjectSession,
} from '@/api/types/project'
import ProjectFilePanel from '@/components/project/ProjectFilePanel'
import ProjectStatusTag from '@/components/project/ProjectStatusTag'
import RenameModal from '@/components/project/RenameModal'
import { PROJECT_NAME_MAX_LENGTH } from '@/components/project/constants'
import ChatPanel from '@/components/session/ChatPanel'
import SessionSidebar from '@/components/session/SessionSidebar'
import { SESSION_LIMIT, SESSION_TITLE_MAX_LENGTH } from '@/components/session/constants'
import styles from '@/pages/projects/ProjectWorkbenchPage.module.css'

const {
  page,
  topbar,
  topbarMain,
  backButton,
  backLabel,
  titleGroup,
  projectName,
  topbarActions,
  pageBody,
  sideDock,
  sidePanel,
  collapsedRail,
  railIcon,
  panelHandle,
  handleButton,
  centerStack,
  chatHost,
  spacer,
  strip,
  stripImporting,
  stripFailed,
  progress,
  center,
  errorBox,
  drawer,
  drawerHead,
  drawerGrabber,
  drawerClose,
  drawerBody,
} = styles

/** 导入轮询间隔：详情处于导入中时定时刷新状态 */
const IMPORT_POLL_INTERVAL_MS = 2500

/** 窄于该宽度时改用底部抽屉承载会话与文件树，避免三栏互相挤压 */
const COMPACT_QUERY = '(max-width: 899.98px)'

/** 收起态的侧边把手宽度 */
const RAIL_WIDTH = 28
/** 对话区需要保留的最小宽度，拖拽调宽与窗口缩放都受它约束 */
const CENTER_MIN_WIDTH = 320
const SESSIONS_MIN_WIDTH = 200
const SESSIONS_MAX_WIDTH = 420
const FILES_MIN_WIDTH = 240
const FILES_MAX_WIDTH = 520
const SESSIONS_DEFAULT_WIDTH = 240
const FILES_DEFAULT_WIDTH = 320

type ResizeSide = 'sessions' | 'files'
type MobilePanel = 'sessions' | 'files'

function clamp(value: number, min: number, max: number): number {
  return Math.max(min, Math.min(value, max))
}

/** 监听媒体查询变化：浏览器缩放或窗口尺寸跨过断点时同步布局形态 */
function useMediaQuery(query: string): boolean {
  const [matches, setMatches] = useState(() => window.matchMedia(query).matches)
  useEffect(() => {
    const media = window.matchMedia(query)
    const sync = (event: MediaQueryListEvent) => setMatches(event.matches)
    media.addEventListener('change', sync)
    return () => media.removeEventListener('change', sync)
  }, [query])
  return matches
}

/**
 * 按工作台实际宽度分配两侧栏宽度：优先保留中间对话区最小宽度，
 * 空间不足时按各自可压缩空间等比收紧，避免依赖 window.innerWidth 造成缩放错位。
 */
function computeSideWidths(
  containerWidth: number,
  sessionsOpen: boolean,
  filesOpen: boolean,
  sessionsPreferred: number,
  filesPreferred: number,
): { left: number; right: number } {
  let left = sessionsOpen
    ? clamp(sessionsPreferred, SESSIONS_MIN_WIDTH, SESSIONS_MAX_WIDTH)
    : RAIL_WIDTH
  let right = filesOpen ? clamp(filesPreferred, FILES_MIN_WIDTH, FILES_MAX_WIDTH) : RAIL_WIDTH
  const maxPanelsWidth = Math.max(0, containerWidth - CENTER_MIN_WIDTH)
  const overflow = left + right - maxPanelsWidth
  if (overflow > 0) {
    const leftExtra = sessionsOpen ? Math.max(0, left - SESSIONS_MIN_WIDTH) : 0
    const rightExtra = filesOpen ? Math.max(0, right - FILES_MIN_WIDTH) : 0
    const totalExtra = leftExtra + rightExtra
    if (totalExtra > 0) {
      const cut = Math.min(overflow, totalExtra)
      left -= cut * (leftExtra / totalExtra)
      right -= cut * (rightExtra / totalExtra)
    }
  }
  return { left: Math.round(left), right: Math.round(right) }
}

function parseProjectId(raw: string | undefined): number | null {
  if (!raw || !/^\d+$/.test(raw)) return null
  const value = Number(raw)
  return Number.isSafeInteger(value) && value > 0 ? value : null
}

/** 首页快捷创建后经路由状态带入的首条提示词；无效或空白返回 null */
function readInitialPrompt(state: unknown): string | null {
  if (typeof state !== 'object' || state === null) return null
  const raw = (state as { initialPrompt?: unknown }).initialPrompt
  if (typeof raw !== 'string') return null
  const content = raw.trim()
  return content ? content : null
}

interface WorkbenchProps {
  projectId: number
}

function Workbench({ projectId }: WorkbenchProps) {
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const { message, modal } = App.useApp()
  const pageRef = useRef<HTMLDivElement>(null)
  const resizeCleanupRef = useRef<(() => void) | null>(null)
  const compact = useMediaQuery(COMPACT_QUERY)
  const [layoutWidth, setLayoutWidth] = useState(() => window.innerWidth)
  const [selectedSessionId, setSelectedSessionId] = useState<number | null>(null)
  // 会话选择与文件树默认收起，把首屏空间留给对话；打开后分隔线上的把手可拖拽调宽
  const [sessionsOpen, setSessionsOpen] = useState(false)
  const [filesOpen, setFilesOpen] = useState(false)
  const [mobilePanel, setMobilePanel] = useState<MobilePanel | null>(null)
  const [sessionsPreferredWidth, setSessionsPreferredWidth] = useState(SESSIONS_DEFAULT_WIDTH)
  const [filesPreferredWidth, setFilesPreferredWidth] = useState(FILES_DEFAULT_WIDTH)
  const [resizingSide, setResizingSide] = useState<ResizeSide | null>(null)
  const [initialPrompt, setInitialPrompt] = useState<string | null>(() =>
    readInitialPrompt(location.state),
  )
  const [renamingProject, setRenamingProject] = useState(false)
  const [renameSessionTarget, setRenameSessionTarget] = useState<ProjectSession | null>(null)
  const sideWidths = computeSideWidths(
    layoutWidth,
    sessionsOpen,
    filesOpen,
    sessionsPreferredWidth,
    filesPreferredWidth,
  )

  // 监听工作台自身宽度：浏览器缩放、窗口变化和移动端旋转都会走到这里
  useEffect(() => {
    const node = pageRef.current
    if (!node) return
    const observer = new ResizeObserver((entries) => {
      const entry = entries[0]
      if (entry && entry.contentRect.width > 0) setLayoutWidth(entry.contentRect.width)
    })
    observer.observe(node)
    return () => observer.disconnect()
  }, [])

  useEffect(() => {
    document.title = '项目工作台 - 搭一下'
  }, [])

  useEffect(
    () => () => {
      resizeCleanupRef.current?.()
      resizeCleanupRef.current = null
    },
    [],
  )

  // 首条提示词只消费一次：清掉路由状态，避免刷新或前进后退时重复发送
  const hasPendingPrompt = initialPrompt !== null
  useEffect(() => {
    if (!hasPendingPrompt) return
    navigate(
      { pathname: location.pathname, search: location.search },
      { replace: true, state: null },
    )
  }, [hasPendingPrompt, location.pathname, location.search, navigate])

  const projectQuery = useQuery({
    queryKey: cacheKey.projectDetail(projectId),
    queryFn: () => fetchProject(projectId),
    refetchInterval: (query) =>
      query.state.data?.initStatus === InitStatus.Importing ? IMPORT_POLL_INTERVAL_MS : false,
  })
  const project = projectQuery.data

  // 会话列表只依赖路由里的项目 ID，与项目详情并行加载，避免串行请求瀑布
  const sessionsQuery = useQuery({
    queryKey: cacheKey.projectSessions(projectId),
    queryFn: () => fetchSessions(projectId),
  })
  const sessions = sessionsQuery.data ?? []

  const selectedSession =
    sessions.find((item) => item.id === selectedSessionId) ??
    sessions.find((item) => item.status === SessionStatus.Active) ??
    sessions[0] ??
    null

  // 导入状态从「导入中」变为「就绪」时提示一次导入完成
  const previousStatusRef = useRef<InitStatus | null>(null)
  const currentStatus = project?.initStatus
  useEffect(() => {
    if (!currentStatus) return
    const previous = previousStatusRef.current
    previousStatusRef.current = currentStatus
    if (previous === InitStatus.Importing && currentStatus === InitStatus.Ready) {
      message.success('导入完成')
    }
  }, [currentStatus, message])

  const invalidateProjectQueries = () => {
    void queryClient.invalidateQueries({ queryKey: cacheKey.projectDetail(projectId) })
    void queryClient.invalidateQueries({ queryKey: cacheKey.projectSessions(projectId) })
    void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.list })
  }

  const renameProjectMutation = useMutation({
    mutationFn: (name: string) => updateProject(projectId, { name }),
    onSuccess: (detail) => {
      message.success('已重命名')
      setRenamingProject(false)
      queryClient.setQueryData(cacheKey.projectDetail(projectId), detail)
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.list })
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
    },
  })

  const deleteProjectMutation = useMutation({
    mutationFn: () => deleteProject(projectId),
    onSuccess: () => {
      message.success('项目已删除，文件将在后台清理')
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.all })
      navigate('/projects', { replace: true })
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectDetail(projectId) })
    },
  })

  const retryMutation = useMutation({
    mutationFn: () => retryProjectInit(projectId),
    onSuccess: (detail) => {
      message.success('已重新提交导入')
      queryClient.setQueryData(cacheKey.projectDetail(projectId), detail)
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectDetail(projectId) })
    },
  })

  const createSessionMutation = useMutation({
    mutationFn: () => createSession(projectId),
    onSuccess: (created) => {
      const sessionsKey = cacheKey.projectSessions(projectId)
      queryClient.setQueryData<ProjectSession[]>(sessionsKey, (old = []) => [
        created,
        ...old
          .filter((item) => item.id !== created.id)
          .map((item): ProjectSession =>
            item.status === SessionStatus.Active
              ? { ...item, status: SessionStatus.History }
              : item,
          ),
      ])
      setSelectedSessionId(created.id)
      message.success('已新建会话，原会话转为历史（只读）')
      invalidateProjectQueries()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      invalidateProjectQueries()
    },
  })

  const renameSessionMutation = useMutation({
    mutationFn: (vars: { sessionId: number; title: string }) =>
      renameSession(projectId, vars.sessionId, vars.title),
    onSuccess: (updated) => {
      setRenameSessionTarget(null)
      message.success('已重命名')
      queryClient.setQueryData<ProjectSession[]>(
        cacheKey.projectSessions(projectId),
        (old = []) => old.map((item) => (item.id === updated.id ? updated : item)),
      )
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectSessions(projectId) })
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
    },
  })

  const deleteSessionMutation = useMutation({
    mutationFn: (session: ProjectSession) => deleteSession(projectId, session.id),
    onSuccess: (result, session) => {
      const sessionsKey = cacheKey.projectSessions(projectId)
      const deletedActive = session.status === SessionStatus.Active
      if (deletedActive) {
        queryClient.setQueryData<ProjectSession[]>(sessionsKey, (old = []) => [
          {
            id: result.activeSessionId,
            title: '新会话',
            status: SessionStatus.Active,
            lastMessageAt: null,
            createTime: '',
            updateTime: '',
          },
          ...old
            .filter((item) => item.id !== session.id)
            .map((item): ProjectSession =>
              item.status === SessionStatus.Active
                ? { ...item, status: SessionStatus.History }
                : item,
            ),
        ])
        setSelectedSessionId(result.activeSessionId)
        message.success('已删除并新建空会话')
      } else {
        setSelectedSessionId((current) => (current === session.id ? null : current))
        message.success('会话已删除')
      }
      invalidateProjectQueries()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      invalidateProjectQueries()
    },
  })

  if (projectQuery.isLoading) {
    return (
      <div className={center}>
        <Spin />
      </div>
    )
  }

  if (projectQuery.error || !project) {
    return (
      <div className={center}>
        <Alert
          className={errorBox ?? ''}
          type="error"
          showIcon
          title="项目加载失败"
          description={projectQuery.error ? apiErrorMessage(projectQuery.error) : '项目不存在'}
          action={
            <Space size={8}>
              <Button size="small" onClick={() => void projectQuery.refetch()}>
                重试
              </Button>
              <Button
                size="small"
                type="primary"
                onClick={() => navigate('/projects', { replace: true })}
              >
                返回项目列表
              </Button>
            </Space>
          }
        />
      </div>
    )
  }

  const handleDeleteProject = () => {
    modal.confirm({
      title: '删除项目',
      content: '删除后项目文件将一并清理，该操作不可恢复。会话与消息记录也会随之关闭。',
      okText: '删除',
      cancelText: '取消',
      okButtonProps: { danger: true },
      onOk: () => deleteProjectMutation.mutate(),
    })
  }

  const handleNewSession = () => {
    if (project.initStatus !== InitStatus.Ready) {
      message.warning('初始内容未就绪，暂不能新建会话')
      return
    }
    const active = sessions.find((item) => item.status === SessionStatus.Active)
    if (active && active.lastMessageAt === null) {
      setSelectedSessionId(active.id)
      message.info('当前已是空会话，直接复用')
      return
    }
    if (sessions.length >= SESSION_LIMIT) {
      message.warning(`会话数量已达上限（${SESSION_LIMIT}）`)
      return
    }
    createSessionMutation.mutate()
  }

  const handleDeleteSession = (session: ProjectSession) => {
    const active = session.status === SessionStatus.Active
    modal.confirm({
      title: '删除会话',
      content: active
        ? '删除当前有效会话后，会自动新建一个空会话；历史消息不再可访问。'
        : '删除后该历史会话不再显示，消息记录不会逐条清理。',
      okText: '删除',
      cancelText: '取消',
      okButtonProps: { danger: true },
      onOk: () => deleteSessionMutation.mutate(session),
    })
  }

  const resizeLimits = (side: ResizeSide) => {
    const current = side === 'sessions' ? sideWidths.left : sideWidths.right
    const otherWidth =
      side === 'sessions'
        ? filesOpen
          ? sideWidths.right
          : RAIL_WIDTH
        : sessionsOpen
          ? sideWidths.left
          : RAIL_WIDTH
    const minWidth = side === 'sessions' ? SESSIONS_MIN_WIDTH : FILES_MIN_WIDTH
    const preferredMax = side === 'sessions' ? SESSIONS_MAX_WIDTH : FILES_MAX_WIDTH
    const maxWidth = Math.max(
      minWidth,
      Math.min(preferredMax, layoutWidth - otherWidth - CENTER_MIN_WIDTH),
    )
    return { current, minWidth, maxWidth }
  }

  const startResize = (side: ResizeSide, event: ReactPointerEvent<HTMLDivElement>) => {
    if (event.button !== 0 || compact) return
    event.preventDefault()
    resizeCleanupRef.current?.()
    const startX = event.clientX
    const { current, minWidth, maxWidth } = resizeLimits(side)
    const handleMove = (moveEvent: PointerEvent) => {
      const delta = side === 'sessions' ? moveEvent.clientX - startX : startX - moveEvent.clientX
      const next = clamp(current + delta, minWidth, maxWidth)
      if (side === 'sessions') setSessionsPreferredWidth(next)
      else setFilesPreferredWidth(next)
    }
    const handleUp = () => {
      document.removeEventListener('pointermove', handleMove)
      document.removeEventListener('pointerup', handleUp)
      resizeCleanupRef.current = null
      setResizingSide(null)
    }
    document.addEventListener('pointermove', handleMove)
    document.addEventListener('pointerup', handleUp)
    setResizingSide(side)
    resizeCleanupRef.current = () => {
      document.removeEventListener('pointermove', handleMove)
      document.removeEventListener('pointerup', handleUp)
    }
  }

  const resizeByKeyboard = (side: ResizeSide, event: ReactKeyboardEvent<HTMLDivElement>) => {
    const { current, minWidth, maxWidth } = resizeLimits(side)
    const step = event.shiftKey ? 48 : 16
    let next: number | null = null
    if (event.key === 'ArrowLeft') {
      next = side === 'sessions' ? current - step : current + step
    } else if (event.key === 'ArrowRight') {
      next = side === 'sessions' ? current + step : current - step
    } else if (event.key === 'Home') {
      next = minWidth
    } else if (event.key === 'End') {
      next = maxWidth
    }
    if (next === null) return
    event.preventDefault()
    if (side === 'sessions') setSessionsPreferredWidth(clamp(next, minWidth, maxWidth))
    else setFilesPreferredWidth(clamp(next, minWidth, maxWidth))
  }

  const importStrip = (
    <>
      {project.initStatus === InitStatus.Importing ? (
        <div className={`${strip} ${stripImporting}`} role="status">
          <Spin size="small" />
          <span>
            正在导入初始内容：
            {project.initSource === InitSource.Zip ? '解压并校验压缩包' : '拉取仓库 zipball'}
            ，完成后才能发送消息
          </span>
          <span className={spacer} />
          <Progress
            className={progress ?? ''}
            percent={42}
            showInfo={false}
            size="small"
            status="active"
            aria-label="导入进度"
          />
        </div>
      ) : null}

      {project.initStatus === InitStatus.Failed ? (
        <div className={`${strip} ${stripFailed}`} role="alert">
          <WarningOutlined />
          <span>
            初始内容导入失败
            {project.initErrorCode ? `（${project.initErrorCode}）` : ''}
            ：已保留来源文件，重试无需重新上传
          </span>
          <span className={spacer} />
          <Button
            size="small"
            loading={retryMutation.isPending}
            onClick={() => retryMutation.mutate()}
          >
            重试导入
          </Button>
        </div>
      ) : null}
    </>
  )

  const sessionPanel = (
    <SessionSidebar
      sessions={sessions}
      selectedSessionId={selectedSession?.id ?? null}
      loading={sessionsQuery.isLoading}
      creating={createSessionMutation.isPending}
      error={sessionsQuery.error}
      onRetry={() => void sessionsQuery.refetch()}
      onSelect={(session) => setSelectedSessionId(session.id)}
      onNew={handleNewSession}
      onRename={setRenameSessionTarget}
      onDelete={handleDeleteSession}
    />
  )

  const chatPanel = (
    <ChatPanel
      projectId={projectId}
      project={project}
      session={selectedSession}
      initialPrompt={initialPrompt}
      onInitialPromptConsumed={() => setInitialPrompt(null)}
    />
  )

  const mobileMoreMenu: MenuProps = {
    items: [
      { key: 'rename', label: '重命名', icon: <EditOutlined aria-hidden /> },
      { key: 'delete', label: '删除', icon: <DeleteOutlined aria-hidden />, danger: true },
    ],
    onClick: ({ key }) => {
      if (key === 'rename') setRenamingProject(true)
      if (key === 'delete') handleDeleteProject()
    },
  }

  return (
    <div
      ref={pageRef}
      className={page}
      data-layout={compact ? 'compact' : 'wide'}
      data-resizing={resizingSide ?? ''}
    >
      <header className={topbar}>
        <div className={topbarMain}>
          <Button
            type="text"
            size="small"
            className={backButton ?? ''}
            icon={<ArrowLeftOutlined aria-hidden />}
            aria-label="返回项目列表"
            onClick={() => navigate('/projects')}
          >
            <span className={backLabel}>项目</span>
          </Button>
          <div className={titleGroup}>
            <h1 className={projectName} title={project.name}>
              {project.name}
            </h1>
            <ProjectStatusTag status={project.initStatus} />
          </div>
        </div>

        {compact ? (
          <div className={topbarActions}>
            <Tooltip title={mobilePanel === 'sessions' ? '收起会话' : '展开会话'}>
              <Button
                type="text"
                size="small"
                icon={<UnorderedListOutlined aria-hidden />}
                aria-label={mobilePanel === 'sessions' ? '收起会话' : '展开会话'}
                aria-expanded={mobilePanel === 'sessions'}
                onClick={() =>
                  setMobilePanel((current) => (current === 'sessions' ? null : 'sessions'))
                }
              />
            </Tooltip>
            <Tooltip title={mobilePanel === 'files' ? '收起文件' : '展开文件'}>
              <Button
                type="text"
                size="small"
                icon={<FolderOutlined aria-hidden />}
                aria-label={mobilePanel === 'files' ? '收起文件' : '展开文件'}
                aria-expanded={mobilePanel === 'files'}
                onClick={() => setMobilePanel((current) => (current === 'files' ? null : 'files'))}
              />
            </Tooltip>
            <Dropdown trigger={['click']} placement="bottomRight" menu={mobileMoreMenu}>
              <Button
                type="text"
                size="small"
                icon={<EllipsisOutlined aria-hidden />}
                aria-label="更多操作"
              />
            </Dropdown>
          </div>
        ) : (
          <div className={topbarActions}>
            <Space size={8}>
              <Button
                size="small"
                icon={<EditOutlined aria-hidden />}
                onClick={() => setRenamingProject(true)}
              >
                重命名
              </Button>
              <Button
                size="small"
                danger
                icon={<DeleteOutlined aria-hidden />}
                onClick={handleDeleteProject}
              >
                删除
              </Button>
            </Space>
          </div>
        )}
      </header>

      <div className={pageBody}>
        {compact ? (
          <>
            <div className={centerStack}>
              {importStrip}
              <div className={chatHost}>{chatPanel}</div>
            </div>
            {mobilePanel ? (
              <section
                className={drawer}
                role="dialog"
                aria-modal="false"
                aria-label={mobilePanel === 'sessions' ? '会话面板' : '项目文件面板'}
              >
                <div className={drawerHead}>
                  <span className={drawerGrabber} aria-hidden="true" />
                  <Button
                    type="text"
                    size="small"
                    className={drawerClose ?? ''}
                    icon={<CloseOutlined aria-hidden />}
                    aria-label={mobilePanel === 'sessions' ? '收起会话' : '收起文件'}
                    onClick={() => setMobilePanel(null)}
                  />
                </div>
                <div className={drawerBody}>
                  {mobilePanel === 'sessions' ? (
                    sessionPanel
                  ) : (
                    <ProjectFilePanel projectId={projectId} project={project} />
                  )}
                </div>
              </section>
            ) : null}
          </>
        ) : (
          <>
            <div className={sideDock}>
              {sessionsOpen ? (
                <>
                  <div className={sidePanel} style={{ width: sideWidths.left }}>
                    {sessionPanel}
                  </div>
                  <div
                    className={panelHandle}
                    role="separator"
                    aria-orientation="vertical"
                    aria-label="调整会话栏宽度"
                    aria-valuenow={Math.round(sideWidths.left)}
                    aria-valuemin={SESSIONS_MIN_WIDTH}
                    aria-valuemax={SESSIONS_MAX_WIDTH}
                    tabIndex={0}
                    onPointerDown={(event) => startResize('sessions', event)}
                    onKeyDown={(event) => resizeByKeyboard('sessions', event)}
                  >
                    <Tooltip title="收起会话" placement="right">
                      <button
                        type="button"
                        className={handleButton}
                        aria-label="收起会话"
                        onPointerDown={(event) => event.stopPropagation()}
                        onClick={() => setSessionsOpen(false)}
                      >
                        <LeftOutlined aria-hidden />
                      </button>
                    </Tooltip>
                  </div>
                </>
              ) : (
                <Tooltip title="展开会话" placement="right">
                  <button
                    type="button"
                    className={collapsedRail}
                    aria-label="展开会话"
                    onClick={() => setSessionsOpen(true)}
                  >
                    <span className={railIcon}>
                      <RightOutlined aria-hidden />
                    </span>
                  </button>
                </Tooltip>
              )}
            </div>

            <div className={centerStack}>
              {importStrip}
              <div className={chatHost}>{chatPanel}</div>
            </div>

            <div className={sideDock}>
              {filesOpen ? (
                <>
                  <div
                    className={panelHandle}
                    role="separator"
                    aria-orientation="vertical"
                    aria-label="调整文件栏宽度"
                    aria-valuenow={Math.round(sideWidths.right)}
                    aria-valuemin={FILES_MIN_WIDTH}
                    aria-valuemax={FILES_MAX_WIDTH}
                    tabIndex={0}
                    onPointerDown={(event) => startResize('files', event)}
                    onKeyDown={(event) => resizeByKeyboard('files', event)}
                  >
                    <Tooltip title="收起文件" placement="left">
                      <button
                        type="button"
                        className={handleButton}
                        aria-label="收起文件"
                        onPointerDown={(event) => event.stopPropagation()}
                        onClick={() => setFilesOpen(false)}
                      >
                        <RightOutlined aria-hidden />
                      </button>
                    </Tooltip>
                  </div>
                  <div className={sidePanel} style={{ width: sideWidths.right }}>
                    <ProjectFilePanel projectId={projectId} project={project} />
                  </div>
                </>
              ) : (
                <Tooltip title="展开文件" placement="left">
                  <button
                    type="button"
                    className={collapsedRail}
                    aria-label="展开文件"
                    onClick={() => setFilesOpen(true)}
                  >
                    <span className={railIcon}>
                      <LeftOutlined aria-hidden />
                    </span>
                  </button>
                </Tooltip>
              )}
            </div>
          </>
        )}
      </div>

      {renamingProject ? (
        <RenameModal
          title="重命名项目"
          label="项目名称（1–64 字）"
          initialValue={project.name}
          maxLength={PROJECT_NAME_MAX_LENGTH}
          loading={renameProjectMutation.isPending}
          onCancel={() => setRenamingProject(false)}
          onSubmit={(name) => renameProjectMutation.mutate(name)}
        />
      ) : null}

      {renameSessionTarget ? (
        <RenameModal
          title="重命名会话"
          label="会话标题（1–100 字）"
          initialValue={renameSessionTarget.title}
          maxLength={SESSION_TITLE_MAX_LENGTH}
          loading={renameSessionMutation.isPending}
          onCancel={() => setRenameSessionTarget(null)}
          onSubmit={(title) =>
            renameSessionMutation.mutate({ sessionId: renameSessionTarget.id, title })
          }
        />
      ) : null}
    </div>
  )
}

/** 项目工作台：路由入口，校验项目 ID 后按项目挂载工作台 */
export default function ProjectWorkbenchPage() {
  const { id } = useParams()
  const projectId = parseProjectId(id)
  if (projectId === null) return <Navigate to="/projects" replace />
  return <Workbench key={projectId} projectId={projectId} />
}

import {
  ArrowLeftOutlined,
  DeleteOutlined,
  EditOutlined,
  WarningOutlined,
} from '@ant-design/icons'
import { AgenticLayout } from '@ant-design/agentic-ui/dist/AgenticLayout/index.js'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Progress, Space, Spin } from 'antd'
import { useEffect, useRef, useState } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import { PROJECT_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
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
  headerTitle,
  headerName,
  spacer,
  strip,
  stripImporting,
  stripFailed,
  progress,
  center,
  errorBox,
  centerStack,
  chatHost,
} = styles

/** 导入轮询间隔：详情处于导入中时定时刷新状态 */
const IMPORT_POLL_INTERVAL_MS = 2500

function parseProjectId(raw: string | undefined): number | null {
  if (!raw || !/^\d+$/.test(raw)) return null
  const value = Number(raw)
  return Number.isSafeInteger(value) && value > 0 ? value : null
}

interface WorkbenchProps {
  projectId: number
}

function Workbench({ projectId }: WorkbenchProps) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { message, modal } = App.useApp()
  const [selectedSessionId, setSelectedSessionId] = useState<number | null>(null)
  const [showFiles, setShowFiles] = useState(true)
  const [renamingProject, setRenamingProject] = useState(false)
  const [renameSessionTarget, setRenameSessionTarget] = useState<ProjectSession | null>(null)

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

  return (
    <div className={page}>
      <AgenticLayout
        header={{
          title: (
            <span className={headerTitle}>
              <Button
                type="text"
                size="small"
                icon={<ArrowLeftOutlined aria-hidden />}
                aria-label="返回项目列表"
                onClick={() => navigate('/projects')}
              >
                项目
              </Button>
              <span className={headerName} title={project.name}>
                {project.name}
              </span>
              <ProjectStatusTag status={project.initStatus} />
            </span>
          ),
          leftCollapsible: false,
          rightCollapsible: false,
          rightCollapsed: !showFiles,
          rightExtra: (
            <Space size={8}>
              <Button
                size="small"
                aria-pressed={showFiles}
                onClick={() => setShowFiles((previous) => !previous)}
              >
                文件
              </Button>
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
          ),
        }}
        leftWidth={240}
        rightWidth={320}
        left={
          <SessionSidebar
            sessions={sessions}
            selectedSessionId={selectedSession?.id ?? null}
            loading={sessionsQuery.isLoading}
            creating={createSessionMutation.isPending}
            onSelect={(session) => setSelectedSessionId(session.id)}
            onNew={handleNewSession}
            onRename={setRenameSessionTarget}
            onDelete={handleDeleteSession}
          />
        }
        center={
          <div className={centerStack}>
            {importStrip}
            <div className={chatHost}>
              <ChatPanel projectId={projectId} project={project} session={selectedSession} />
            </div>
          </div>
        }
        right={<ProjectFilePanel projectId={projectId} project={project} />}
      />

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

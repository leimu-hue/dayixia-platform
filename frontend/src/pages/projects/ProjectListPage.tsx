import { FolderAddOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Input, Spin, Tag } from 'antd'
import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { PROJECT_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { ApiError, apiErrorMessage } from '@/api/errors'
import { deleteProject, fetchProjects, retryProjectInit, updateProject } from '@/api/project'
import { ErrorCode } from '@/api/types/common'
import {
  InitStatus,
  type ProjectPageQuery,
  type ProjectSummary,
} from '@/api/types/project'
import ProjectCard from '@/components/project/ProjectCard'
import RenameModal from '@/components/project/RenameModal'
import {
  PROJECT_LIMIT,
  PROJECT_NAME_MAX_LENGTH,
  PROJECT_PAGE_SIZE,
} from '@/components/project/constants'

// 新建弹窗含上传、页签等较重组件，只在打开时加载
const CreateProjectModal = lazy(() => import('@/components/project/CreateProjectModal'))

/** 窄屏顶部有 56px 导航栏，最小高度按视口减导航计算；桌面端整屏高度都归内容区 */
const PAGE_CLASS =
  'box-border flex min-h-[calc(100dvh-56px)] flex-col px-3.5 pt-4 pb-6 md:min-h-dvh md:px-7 md:pt-6 md:pb-8'
// 卡片网格：列宽下限 300px，按容器宽度自动填充
const GRID_CLASS = 'grid grid-cols-[repeat(auto-fill,minmax(300px,1fr))] gap-4'
// 空态文案限宽约 36em，避免长句在宽屏上撑成一整行
const EMPTY_TEXT_CLASS = 'm-0 mb-2.5 max-w-[36em] text-sm leading-relaxed text-fg-secondary'

/** 导入轮询间隔：列表中存在导入中的项目时定时刷新状态 */
const IMPORT_POLL_INTERVAL_MS = 2500

/** 我的项目：卡片列表、搜索、配额与项目生命周期操作 */
export default function ProjectListPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { message, modal } = App.useApp()
  const [keywordInput, setKeywordInput] = useState('')
  const [createOpen, setCreateOpen] = useState(false)
  const [renameTarget, setRenameTarget] = useState<ProjectSummary | null>(null)
  const keyword = keywordInput.trim()

  const listQuery = useQuery({
    queryKey: cacheKey.projects({ page: 1, size: PROJECT_PAGE_SIZE, keyword }),
    queryFn: () => {
      const params: ProjectPageQuery = { page: 1, size: PROJECT_PAGE_SIZE }
      if (keyword) params.keyword = keyword
      return fetchProjects(params)
    },
    placeholderData: keepPreviousData,
    refetchInterval: (query) => {
      const list = query.state.data?.list ?? []
      return list.some((item) => item.initStatus === InitStatus.Importing)
        ? IMPORT_POLL_INTERVAL_MS
        : false
    },
  })

  // 有关键字时列表 total 只是命中数，配额总数需要单独查一次全量总数
  const quotaQuery = useQuery({
    queryKey: cacheKey.projects({ page: 1, size: 1, quota: true }),
    queryFn: () => fetchProjects({ page: 1, size: 1 }),
    enabled: keyword !== '',
  })

  // 关键字搜索时配额总数独立查询；首次查询期间显示占位符，不误报 0
  const totalCount = keyword ? quotaQuery.data?.total : listQuery.data?.total
  const list = listQuery.data?.list ?? []

  const invalidateProjects = () => {
    void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.all })
  }

  // 记录上一轮处于「导入中」的项目：轮询拿到「就绪」时提示一次导入完成
  const importingIdsRef = useRef<Set<number>>(new Set())
  useEffect(() => {
    if (!listQuery.data) return
    const previous = importingIdsRef.current
    const next = new Set<number>()
    let completed = false
    for (const project of listQuery.data.list) {
      if (project.initStatus === InitStatus.Importing) {
        next.add(project.id)
      } else if (project.initStatus === InitStatus.Ready && previous.has(project.id)) {
        completed = true
      }
    }
    importingIdsRef.current = next
    if (completed) message.success('导入完成')
  }, [listQuery.data, message])

  const renameMutation = useMutation({
    mutationFn: (vars: { id: number; name: string }) =>
      updateProject(vars.id, { name: vars.name }),
    onSuccess: () => {
      message.success('已重命名')
      setRenameTarget(null)
      invalidateProjects()
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === ErrorCode.ProjectNameExists) {
        message.error('项目名称已存在')
        return
      }
      message.error(apiErrorMessage(error))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (projectId: number) => deleteProject(projectId),
    onSuccess: () => {
      message.success('项目已删除，文件将在后台清理')
      invalidateProjects()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      invalidateProjects()
    },
  })

  const retryMutation = useMutation({
    mutationFn: (projectId: number) => retryProjectInit(projectId),
    onSuccess: () => {
      message.success('已重新提交导入')
      invalidateProjects()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      invalidateProjects()
    },
  })

  const handleDelete = (project: ProjectSummary) => {
    modal.confirm({
      title: '删除项目',
      content: '删除后项目文件将一并清理，该操作不可恢复。会话与消息记录也会随之关闭。',
      okText: '删除',
      cancelText: '取消',
      okButtonProps: { danger: true },
      onOk: () => deleteMutation.mutate(project.id),
    })
  }

  const handleCreated = () => {
    setCreateOpen(false)
    invalidateProjects()
  }

  const emptyResult = listQuery.isError && list.length === 0

  const renderBody = () => {
    if (listQuery.isLoading) {
      return (
        <div className="flex min-h-70 flex-1 items-center justify-center">
          <Spin />
        </div>
      )
    }
    if (emptyResult) return null
    if (list.length === 0 && !keyword) {
      return (
        <div className="flex flex-col items-center gap-2 px-5 pt-18 pb-20 text-center">
          <div
            className="mb-2.5 grid size-21 place-items-center rounded-3xl bg-primary-bg text-4xl text-primary"
            aria-hidden="true"
          >
            <FolderAddOutlined />
          </div>
          <h2 className="m-0 text-lg font-semibold text-fg">还没有项目</h2>
          <p className={EMPTY_TEXT_CLASS}>
            项目是会话与文件的容器：可以空白创建，也可以从压缩包或 GitHub 仓库导入。
          </p>
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => setCreateOpen(true)}
          >
            新建第一个项目
          </Button>
        </div>
      )
    }
    return (
      <div className={GRID_CLASS}>
        {list.length === 0 ? (
          <p className="col-span-full m-0 py-14 text-center text-sm text-fg-tertiary">
            没有匹配的项目
          </p>
        ) : (
          list.map((project) => (
            <ProjectCard
              key={project.id}
              project={project}
              retrying={
                retryMutation.isPending && retryMutation.variables === project.id
              }
              onOpen={(target) => navigate(`/projects/${target.id}`)}
              onRename={setRenameTarget}
              onRetry={(target) => retryMutation.mutate(target.id)}
              onDelete={handleDelete}
            />
          ))
        )}
      </div>
    )
  }

  return (
    <div className={PAGE_CLASS}>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="m-0 text-2xl font-semibold tracking-tight text-fg">我的项目</h1>
          <p className="mt-1 mb-0 text-sm leading-relaxed text-fg-secondary">
            个人工作区 · 项目承载会话与项目文件，具体能做什么由智能体决定
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Tag className="me-0">
            {totalCount ?? '—'} / {PROJECT_LIMIT} 个项目
          </Tag>
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => setCreateOpen(true)}
          >
            新建项目
          </Button>
        </div>
      </div>

      <div className="mb-4 flex flex-wrap items-center gap-2">
        <Input
          className="w-full max-w-full md:w-70"
          allowClear
          prefix={<SearchOutlined />}
          placeholder="搜索项目名称或描述"
          aria-label="搜索项目"
          value={keywordInput}
          onChange={(event) => setKeywordInput(event.target.value)}
        />
        <span className="flex-1" />
        <span className="text-xs text-fg-tertiary">按更新时间排序</span>
      </div>

      {listQuery.error ? (
        <Alert
          type="error"
          showIcon
          className="mb-4"
          title="项目列表加载失败"
          description={apiErrorMessage(listQuery.error)}
          action={
            <Button size="small" onClick={() => void listQuery.refetch()}>
              重试
            </Button>
          }
        />
      ) : null}

      {renderBody()}

      {createOpen ? (
        <Suspense fallback={null}>
          <CreateProjectModal onClose={() => setCreateOpen(false)} onCreated={handleCreated} />
        </Suspense>
      ) : null}

      {renameTarget ? (
        <RenameModal
          title="重命名项目"
          label="项目名称（1–64 字）"
          initialValue={renameTarget.name}
          maxLength={PROJECT_NAME_MAX_LENGTH}
          loading={renameMutation.isPending}
          onCancel={() => setRenameTarget(null)}
          onSubmit={(name) => renameMutation.mutate({ id: renameTarget.id, name })}
        />
      ) : null}
    </div>
  )
}

import {
  CloseOutlined,
  FileImageOutlined,
  FileOutlined,
  FolderOpenOutlined,
  FolderOutlined,
  ReloadOutlined,
  RightOutlined,
} from '@ant-design/icons'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Spin, Tag } from 'antd'
import { lazy, Suspense, useState } from 'react'
import { PROJECT_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import {
  fetchProjectFiles,
  fetchTextPreview,
  projectRawFileUrl,
} from '@/api/project'
import {
  FileNodeType,
  InitStatus,
  type FileNode,
  type ProjectDetail,
} from '@/api/types/project'
import { cn } from '@/components/common/shared/cn'
import {
  FilePreviewKind,
  formatSize,
  isImagePath,
  resolveFilePreview,
} from '@/components/project/constants'

// 文本预览内置 Markdown / 代码高亮渲染器，体积较大，点击文本文件时再加载
const FilePreview = lazy(() => import('@/components/common/preview/FilePreview'))

const TREE_ITEM_CLASS =
  'flex w-full cursor-pointer items-center gap-1.5 rounded-md border-0 bg-transparent px-1.5 py-1 text-left text-xs leading-normal text-fg transition-colors duration-200 ease-out hover:bg-fill-tertiary focus-visible:outline-2 focus-visible:outline-primary focus-visible:-outline-offset-2'
const TREE_ICON_CLASS = 'flex-none text-fg-tertiary'
const DIR_ICON_CLASS = 'flex-none text-fg-secondary'
const CHEVRON_CLASS = 'flex-none text-xs text-fg-tertiary transition-transform duration-200 ease-out'
const EMPTY_DIR_CLASS = 'py-1 pr-2 pl-7 text-xs text-fg-tertiary'
// 预览区最多占文件面板高度的 54%，剩余空间留给目录树
const PREVIEW_CLASS = 'flex max-h-[54%] min-h-0 flex-none flex-col border-t border-border-secondary'

interface ProjectFilePanelProps {
  projectId: number
  project: Pick<ProjectDetail, 'initStatus'>
}

interface DirectoryNodeProps {
  projectId: number
  node: FileNode
  depth: number
  previewPath: string | null
  onPreview: (node: FileNode) => void
}

function FileRow({
  node,
  depth,
  active,
  onPreview,
}: {
  node: FileNode
  depth: number
  active: boolean
  onPreview: (node: FileNode) => void
}) {
  return (
    <button
      type="button"
      className={cn(TREE_ITEM_CLASS, active && 'bg-primary-bg text-primary')}
      style={{ paddingLeft: 6 + depth * 14 }}
      title={node.path}
      onClick={() => onPreview(node)}
    >
      {isImagePath(node.path) ? (
        <FileImageOutlined className={TREE_ICON_CLASS} aria-hidden />
      ) : (
        <FileOutlined className={TREE_ICON_CLASS} aria-hidden />
      )}
      <span className="min-w-0 flex-1 truncate">{node.name}</span>
      <span className="flex-none text-xs text-fg-tertiary">{formatSize(node.size)}</span>
    </button>
  )
}

function DirectoryNode({
  projectId,
  node,
  depth,
  previewPath,
  onPreview,
}: DirectoryNodeProps) {
  const [expanded, setExpanded] = useState(false)
  const childrenQuery = useQuery({
    queryKey: cacheKey.projectFiles(projectId, node.path),
    queryFn: () => fetchProjectFiles(projectId, node.path),
    enabled: expanded,
  })
  const children = childrenQuery.data ?? []

  return (
    <>
      <button
        type="button"
        className={TREE_ITEM_CLASS}
        style={{ paddingLeft: 6 + depth * 14 }}
        aria-expanded={expanded}
        title={node.path}
        onClick={() => setExpanded((previous) => !previous)}
      >
        <RightOutlined
          className={cn(CHEVRON_CLASS, expanded && 'rotate-90')}
          aria-hidden
        />
        {expanded ? (
          <FolderOpenOutlined className={DIR_ICON_CLASS} aria-hidden />
        ) : (
          <FolderOutlined className={DIR_ICON_CLASS} aria-hidden />
        )}
        <span className="min-w-0 flex-1 truncate">{node.name}</span>
      </button>
      {expanded ? (
        <>
          {childrenQuery.isLoading ? (
            <div className="flex items-center justify-center py-5">
              <Spin size="small" />
            </div>
          ) : null}
          {childrenQuery.error ? (
            <div className={EMPTY_DIR_CLASS}>
              {apiErrorMessage(childrenQuery.error)}{' '}
              <Button
                type="link"
                size="small"
                className="h-auto p-0"
                onClick={() => void childrenQuery.refetch()}
              >
                重试
              </Button>
            </div>
          ) : null}
          {!childrenQuery.isLoading && !childrenQuery.error && children.length === 0 ? (
            <div className={EMPTY_DIR_CLASS}>空目录</div>
          ) : null}
          {children.map((child) =>
            child.type === FileNodeType.Dir ? (
              <DirectoryNode
                key={child.path}
                projectId={projectId}
                node={child}
                depth={depth + 1}
                previewPath={previewPath}
                onPreview={onPreview}
              />
            ) : (
              <FileRow
                key={child.path}
                node={child}
                depth={depth + 1}
                active={previewPath === child.path}
                onPreview={onPreview}
              />
            ),
          )}
        </>
      ) : null}
    </>
  )
}

function TextPreviewBody({ projectId, file }: { projectId: number; file: FileNode }) {
  const textQuery = useQuery({
    queryKey: cacheKey.projectTextPreview(projectId, file.path),
    queryFn: () => fetchTextPreview(projectId, file.path),
  })
  if (textQuery.isLoading) {
    return (
      <div className="flex items-center justify-center py-5">
        <Spin size="small" />
      </div>
    )
  }
  if (textQuery.error) {
    return (
      <Alert
        type="error"
        showIcon
        className="m-3"
        title="文本预览失败"
        description={apiErrorMessage(textQuery.error)}
        action={
          <Button size="small" onClick={() => void textQuery.refetch()}>
            重试
          </Button>
        }
      />
    )
  }
  return (
    <div className="min-h-0 flex-1 overflow-auto px-3 py-2.5 text-xs leading-relaxed whitespace-pre-wrap break-words text-fg">
      <Suspense
        fallback={
          <div className="flex items-center justify-center py-5">
            <Spin size="small" />
          </div>
        }
      >
        <FilePreview path={file.path} content={textQuery.data?.content ?? ''} />
      </Suspense>
    </div>
  )
}

function ImagePreviewBody({ projectId, file }: { projectId: number; file: FileNode }) {
  const [failed, setFailed] = useState(false)
  if (failed) {
    return (
      <p className="m-0 px-3 py-4 text-xs leading-relaxed text-fg-tertiary">图片加载失败</p>
    )
  }
  return (
    <div className="min-h-0 flex-1 overflow-auto px-3 py-2.5 text-xs leading-relaxed whitespace-pre-wrap break-words text-fg">
      <img
        className="mx-auto my-0 block max-h-70 max-w-full rounded-lg border border-dashed border-border-secondary object-contain"
        src={projectRawFileUrl(projectId, file.path)}
        alt={file.name}
        onError={() => setFailed(true)}
      />
    </div>
  )
}

/** 项目文件面板：只读目录树与文件预览，不提供上传、下载与删除 */
export default function ProjectFilePanel({ projectId, project }: ProjectFilePanelProps) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [previewFile, setPreviewFile] = useState<FileNode | null>(null)
  const ready = project.initStatus === InitStatus.Ready

  const rootQuery = useQuery({
    queryKey: cacheKey.projectFiles(projectId, ''),
    queryFn: () => fetchProjectFiles(projectId, ''),
    enabled: ready,
  })

  const handleRefresh = () => {
    message.success('文件列表已刷新')
    void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.files })
    void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.textPreview })
  }

  const renderTree = () => {
    if (!ready) {
      return (
        <p className="m-0 px-3 py-4 text-xs leading-relaxed text-fg-tertiary">
          {project.initStatus === InitStatus.Importing
            ? '初始内容导入完成后可见'
            : '导入失败，暂无文件'}
        </p>
      )
    }
    if (rootQuery.isLoading) {
      return (
        <div className="flex items-center justify-center py-5">
          <Spin size="small" />
        </div>
      )
    }
    if (rootQuery.error) {
      return (
        <Alert
          type="error"
          showIcon
          className="m-2"
          title="文件列表加载失败"
          description={apiErrorMessage(rootQuery.error)}
          action={
            <Button size="small" onClick={() => void rootQuery.refetch()}>
              重试
            </Button>
          }
        />
      )
    }
    const nodes = rootQuery.data ?? []
    if (nodes.length === 0) {
      return (
        <p className="m-0 px-3 py-4 text-xs leading-relaxed text-fg-tertiary">项目目录为空</p>
      )
    }
    return nodes.map((node) =>
      node.type === FileNodeType.Dir ? (
        <DirectoryNode
          key={node.path}
          projectId={projectId}
          node={node}
          depth={0}
          previewPath={previewFile?.path ?? null}
          onPreview={setPreviewFile}
        />
      ) : (
        <FileRow
          key={node.path}
          node={node}
          depth={0}
          active={previewFile?.path === node.path}
          onPreview={setPreviewFile}
        />
      ),
    )
  }

  const renderPreview = () => {
    if (!previewFile) return null
    const kind = resolveFilePreview(previewFile.path)
    return (
      <div className={PREVIEW_CLASS}>
        <div className="flex flex-none items-center gap-1.5 border-b border-border-secondary px-3 py-2">
          {isImagePath(previewFile.path) ? (
            <FileImageOutlined className={TREE_ICON_CLASS} aria-hidden />
          ) : (
            <FileOutlined className={TREE_ICON_CLASS} aria-hidden />
          )}
          <span className="min-w-0 truncate text-xs font-semibold text-fg" title={previewFile.path}>
            {previewFile.name}
          </span>
          <span className="flex-none text-xs text-fg-tertiary">{formatSize(previewFile.size)}</span>
          <span className="flex-1" />
          <Button
            type="text"
            size="small"
            icon={<CloseOutlined />}
            aria-label="关闭预览"
            onClick={() => setPreviewFile(null)}
          />
        </div>
        {kind === FilePreviewKind.Text ? (
          <TextPreviewBody projectId={projectId} file={previewFile} />
        ) : null}
        {kind === FilePreviewKind.Image ? (
          <ImagePreviewBody key={previewFile.path} projectId={projectId} file={previewFile} />
        ) : null}
        {kind === FilePreviewKind.Unsupported ? (
          <p className="m-0 px-3 py-4 text-xs leading-relaxed text-fg-tertiary">
            文件不支持预览（42244）
          </p>
        ) : null}
      </div>
    )
  }

  return (
    <aside className="flex h-full w-full min-h-0 flex-col bg-container">
      <div className="flex flex-none items-center gap-1.5 border-b border-border-secondary px-3 py-2.5">
        <h2 className="m-0 text-sm font-semibold text-fg">项目文件</h2>
        <Tag className="me-0">只读</Tag>
        <span className="flex-1" />
        <Button
          type="text"
          size="small"
          icon={<ReloadOutlined />}
          aria-label="刷新文件列表"
          title="刷新"
          onClick={handleRefresh}
        />
      </div>

      <div className="min-h-0 flex-1 overflow-auto p-1.5">{renderTree()}</div>

      {renderPreview()}

      <div className="flex flex-none items-center gap-1 border-t border-border-secondary px-3 py-2 text-xs text-fg-tertiary">
        不提供上传、下载与删除
      </div>
    </aside>
  )
}

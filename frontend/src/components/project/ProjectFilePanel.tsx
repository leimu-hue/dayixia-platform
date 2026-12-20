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
import { apiErrorMessage } from '@/api/client'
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
import {
  FilePreviewKind,
  formatSize,
  isImagePath,
  resolveFilePreview,
} from '@/components/project/constants'
import styles from '@/components/project/ProjectFilePanel.module.css'

// 文本预览内置 Markdown / 代码高亮渲染器，体积较大，点击文本文件时再加载
const FilePreview = lazy(() => import('@/components/common/preview/FilePreview'))

const {
  files,
  head,
  headTitle,
  spacer,
  tree,
  treeItem,
  treeItemActive,
  treeIcon,
  dirIcon,
  chevron,
  chevronOpen,
  name,
  size,
  hint,
  emptyDir,
  center,
  preview,
  previewHead,
  previewName,
  previewSize,
  previewBody,
  previewImage,
  foot,
} = styles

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
      className={`${treeItem} ${active ? treeItemActive : ''}`}
      style={{ paddingLeft: 6 + depth * 14 }}
      title={node.path}
      onClick={() => onPreview(node)}
    >
      {isImagePath(node.path) ? (
        <FileImageOutlined className={treeIcon} aria-hidden />
      ) : (
        <FileOutlined className={treeIcon} aria-hidden />
      )}
      <span className={name}>{node.name}</span>
      <span className={size}>{formatSize(node.size)}</span>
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
        className={treeItem}
        style={{ paddingLeft: 6 + depth * 14 }}
        aria-expanded={expanded}
        title={node.path}
        onClick={() => setExpanded((previous) => !previous)}
      >
        <RightOutlined
          className={expanded ? `${chevron} ${chevronOpen}` : chevron}
          aria-hidden
        />
        {expanded ? (
          <FolderOpenOutlined className={`${treeIcon} ${dirIcon}`} aria-hidden />
        ) : (
          <FolderOutlined className={`${treeIcon} ${dirIcon}`} aria-hidden />
        )}
        <span className={name}>{node.name}</span>
      </button>
      {expanded ? (
        <>
          {childrenQuery.isLoading ? (
            <div className={center}>
              <Spin size="small" />
            </div>
          ) : null}
          {childrenQuery.error ? (
            <div className={emptyDir}>
              {apiErrorMessage(childrenQuery.error)}{' '}
              <Button
                type="link"
                size="small"
                style={{ padding: 0, height: 'auto' }}
                onClick={() => void childrenQuery.refetch()}
              >
                重试
              </Button>
            </div>
          ) : null}
          {!childrenQuery.isLoading && !childrenQuery.error && children.length === 0 ? (
            <div className={emptyDir}>空目录</div>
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
      <div className={center}>
        <Spin size="small" />
      </div>
    )
  }
  if (textQuery.error) {
    return (
      <Alert
        type="error"
        showIcon
        style={{ margin: 12 }}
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
    <div className={previewBody}>
      <Suspense
        fallback={
          <div className={center}>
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
    return <div className={hint}>图片加载失败</div>
  }
  return (
    <div className={previewBody}>
      <img
        className={previewImage}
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
        <p className={hint}>
          {project.initStatus === InitStatus.Importing
            ? '初始内容导入完成后可见'
            : '导入失败，暂无文件'}
        </p>
      )
    }
    if (rootQuery.isLoading) {
      return (
        <div className={center}>
          <Spin size="small" />
        </div>
      )
    }
    if (rootQuery.error) {
      return (
        <Alert
          type="error"
          showIcon
          style={{ margin: 8 }}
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
      return <p className={hint}>项目目录为空</p>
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
      <div className={preview}>
        <div className={previewHead}>
          {isImagePath(previewFile.path) ? (
            <FileImageOutlined className={treeIcon} aria-hidden />
          ) : (
            <FileOutlined className={treeIcon} aria-hidden />
          )}
          <span className={previewName} title={previewFile.path}>
            {previewFile.name}
          </span>
          <span className={previewSize}>{formatSize(previewFile.size)}</span>
          <span className={spacer} />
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
          <ImagePreviewBody projectId={projectId} file={previewFile} />
        ) : null}
        {kind === FilePreviewKind.Unsupported ? (
          <div className={hint}>文件不支持预览（42244）</div>
        ) : null}
      </div>
    )
  }

  return (
    <aside className={files}>
      <div className={head}>
        <h2 className={headTitle}>项目文件</h2>
        <Tag style={{ marginInlineEnd: 0 }}>只读</Tag>
        <span className={spacer} />
        <Button
          type="text"
          size="small"
          icon={<ReloadOutlined />}
          aria-label="刷新文件列表"
          title="刷新"
          onClick={handleRefresh}
        />
      </div>

      <div className={tree}>{renderTree()}</div>

      {renderPreview()}

      <div className={foot}>不提供上传、下载与删除</div>
    </aside>
  )
}

import { Button, Card, Tag } from 'antd'
import type { KeyboardEvent } from 'react'
import { InitSource, InitStatus, type ProjectSummary } from '@/api/types/project'
import { formatShortDate } from '@/components/common/shared/format'
import { INIT_SOURCE_LABELS } from '@/components/project/constants'
import ProjectStatusTag from '@/components/project/ProjectStatusTag'

const CARD_CLASS =
  'cursor-pointer transition-[border-color,box-shadow] duration-200 ease-out hover:border-primary hover:shadow-tertiary focus-visible:border-primary focus-visible:shadow-tertiary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

interface ProjectCardProps {
  project: ProjectSummary
  retrying: boolean
  onOpen: (project: ProjectSummary) => void
  onRename: (project: ProjectSummary) => void
  onRetry: (project: ProjectSummary) => void
  onDelete: (project: ProjectSummary) => void
}

/** 我的项目卡片：展示状态、描述、来源与会话数，底部提供打开 / 重命名 / 重试 / 删除 */
export default function ProjectCard({
  project,
  retrying,
  onOpen,
  onRename,
  onRetry,
  onDelete,
}: ProjectCardProps) {
  const canRetry =
    project.initStatus === InitStatus.Failed && project.initSource !== InitSource.Blank

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.target !== event.currentTarget) return
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      onOpen(project)
    }
  }

  return (
    <Card
      hoverable
      className={CARD_CLASS}
      styles={{ body: { padding: 16 } }}
      role="button"
      tabIndex={0}
      aria-label={`打开项目 ${project.name}`}
      onClick={() => onOpen(project)}
      onKeyDown={handleKeyDown}
    >
      <div className="flex min-h-38 flex-col gap-2.5">
        <div className="flex items-start justify-between gap-2">
          <h3 className="m-0 min-w-0 truncate text-base font-semibold text-fg" title={project.name}>
            {project.name}
          </h3>
          <ProjectStatusTag status={project.initStatus} />
        </div>

        <p className="m-0 line-clamp-2 min-h-10 text-sm leading-normal text-fg-secondary">
          {project.description || '暂无描述'}
        </p>

        <div className="flex flex-wrap items-center gap-x-1.5 gap-y-1 text-xs text-fg-tertiary">
          <Tag className="me-0">{INIT_SOURCE_LABELS[project.initSource]}</Tag>
          <span>·</span>
          <span>{project.sessionCount} 个会话</span>
          <span>·</span>
          <span>更新于 {formatShortDate(project.updateTime)}</span>
        </div>

        <div className="mt-auto flex items-center gap-0.5 pt-1">
          <Button
            size="small"
            type="text"
            onClick={(event) => {
              event.stopPropagation()
              onOpen(project)
            }}
          >
            打开
          </Button>
          <Button
            size="small"
            type="text"
            onClick={(event) => {
              event.stopPropagation()
              onRename(project)
            }}
          >
            重命名
          </Button>
          <span className="flex-1" />
          {canRetry ? (
            <Button
              size="small"
              loading={retrying}
              onClick={(event) => {
                event.stopPropagation()
                onRetry(project)
              }}
            >
              重试导入
            </Button>
          ) : null}
          <Button
            size="small"
            type="text"
            danger
            onClick={(event) => {
              event.stopPropagation()
              onDelete(project)
            }}
          >
            删除
          </Button>
        </div>
      </div>
    </Card>
  )
}
